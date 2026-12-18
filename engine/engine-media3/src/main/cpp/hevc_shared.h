// Decoded frames are simultaneously HEVC reference pictures and read-only SSBOs.
// Never unmap a slot while either FFmpeg or a submitted draw still references it.
#define VK_USE_PLATFORM_ANDROID_KHR
#include <vulkan/vulkan.h>
#include <android/log.h>
#include <stdatomic.h>
#include <libavutil/imgutils.h>

#define VK_TRY(call) do { VkResult result_ = (call); if (result_ != VK_SUCCESS) { \
    __android_log_print(ANDROID_LOG_WARN, "SakuroVk", "line %d: Vulkan error %d", __LINE__, result_); \
    return 0; } } while (0)

enum { SLOT_COUNT = 24, MAX_IMAGES = 8 };
typedef struct {
    atomic_bool busy;
    VkBuffer buffer;
    VkDeviceMemory memory;
    uint8_t *base;
    size_t capacity;
    int needs_flush;
} SharedSlot;

typedef struct {
    int offsets[4], strides[4], geometry[4];
    float range[4], krkb[2];
} FrameLayout;

typedef struct {
    VkInstance instance;
    VkPhysicalDevice physical;
    VkDevice device;
    uint32_t family;
    VkQueue queue;
    uint32_t memory_types, coherent_types, max_range;
    SharedSlot slots[SLOT_COUNT];
    atomic_bool disabled;

    ANativeWindow *window;
    VkSurfaceKHR surface;
    VkSwapchainKHR swapchain;
    VkExtent2D extent;
    VkRenderPass pass;
    VkImageView views[MAX_IMAGES];
    VkFramebuffer targets[MAX_IMAGES];
    VkSemaphore ready[MAX_IMAGES], acquired;
    VkDescriptorSetLayout bindings;
    VkDescriptorPool descriptors;
    VkDescriptorSet set;
    VkPipelineLayout layout;
    VkPipeline pipeline;
    VkShaderModule modules[2];
    VkCommandPool pool;
    VkCommandBuffer cmd;
    VkFence fence;
    AVBufferRef *in_flight;
} SharedVideo;

static atomic_int shared_frames;

static int shared_init(SharedVideo *v) {
    const char *extensions[] = {VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
    VkApplicationInfo app = {.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO,
        .pApplicationName = "Sakuro", .apiVersion = VK_API_VERSION_1_1};
    VkInstanceCreateInfo ci = {.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO,
        .pApplicationInfo = &app, .enabledExtensionCount = 2, .ppEnabledExtensionNames = extensions};
    VK_TRY(vkCreateInstance(&ci, NULL, &v->instance));
    uint32_t count = 0;
    VK_TRY(vkEnumeratePhysicalDevices(v->instance, &count, NULL));
    if (!count) return 0;
    count = 1;
    VkResult result = vkEnumeratePhysicalDevices(v->instance, &count, &v->physical);
    if (!count || (result != VK_SUCCESS && result != VK_INCOMPLETE)) return 0;
    VkPhysicalDeviceMemoryProperties memory;
    vkGetPhysicalDeviceMemoryProperties(v->physical, &memory);
    VkMemoryPropertyFlags required = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
        VK_MEMORY_PROPERTY_HOST_CACHED_BIT | VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
    for (uint32_t i = 0; i < memory.memoryTypeCount; ++i) {
        VkMemoryPropertyFlags flags = memory.memoryTypes[i].propertyFlags;
        if ((flags & required) == required) v->memory_types |= 1u << i;
        if (flags & VK_MEMORY_PROPERTY_HOST_COHERENT_BIT) v->coherent_types |= 1u << i;
    }
    if (!v->memory_types) return 0;
    VkPhysicalDeviceProperties properties;
    vkGetPhysicalDeviceProperties(v->physical, &properties);
    v->max_range = properties.limits.maxStorageBufferRange;
    VkQueueFamilyProperties families[32];
    count = 32;
    vkGetPhysicalDeviceQueueFamilyProperties(v->physical, &count, families);
    while (v->family < count && !(families[v->family].queueFlags & VK_QUEUE_GRAPHICS_BIT)) v->family++;
    if (v->family == count) return 0;
    float priority = 1;
    VkDeviceQueueCreateInfo queue = {.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO,
        .queueFamilyIndex = v->family, .queueCount = 1, .pQueuePriorities = &priority};
    const char *swap = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
    VkDeviceCreateInfo device = {.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO,
        .queueCreateInfoCount = 1, .pQueueCreateInfos = &queue,
        .enabledExtensionCount = 1, .ppEnabledExtensionNames = &swap};
    VK_TRY(vkCreateDevice(v->physical, &device, NULL, &v->device));
    vkGetDeviceQueue(v->device, v->family, 0, &v->queue);
    return 1;
}

static void free_slot(VkDevice device, SharedSlot *slot) {
    if (slot->base) vkUnmapMemory(device, slot->memory);
    vkDestroyBuffer(device, slot->buffer, NULL);
    vkFreeMemory(device, slot->memory, NULL);
    slot->buffer = VK_NULL_HANDLE;
    slot->memory = VK_NULL_HANDLE;
    slot->base = NULL;
    slot->capacity = 0;
}

static int allocate_slot(SharedVideo *v, SharedSlot *slot, size_t size) {
    free_slot(v->device, slot);
    VkBufferCreateInfo buffer = {.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO,
        .size = size, .usage = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT};
    VK_TRY(vkCreateBuffer(v->device, &buffer, NULL, &slot->buffer));
    VkMemoryRequirements req;
    vkGetBufferMemoryRequirements(v->device, slot->buffer, &req);
    uint32_t types = v->memory_types & req.memoryTypeBits;
    if (!types) return 0;
    // Motion compensation repeatedly reads reference pictures. Avoid uncached
    // mappings even when coherent. GLES can upload from normal cached RAM.
    if (types & v->coherent_types) types &= v->coherent_types;
    slot->needs_flush = !(types & v->coherent_types);
    VkMemoryAllocateInfo alloc = {.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,
        .allocationSize = req.size, .memoryTypeIndex = __builtin_ctz(types)};
    VK_TRY(vkAllocateMemory(v->device, &alloc, NULL, &slot->memory));
    VK_TRY(vkBindBufferMemory(v->device, slot->buffer, slot->memory, 0));
    void *ptr;
    VK_TRY(vkMapMemory(v->device, slot->memory, 0, VK_WHOLE_SIZE, 0, &ptr));
    slot->base = ptr;
    slot->capacity = size;
    return ((uintptr_t)ptr & 63) == 0;
}

static void return_slot(void *opaque, uint8_t *data) {
    SharedSlot *slot = opaque;
    atomic_store(&slot->busy, 0);
}

// Called from FFmpeg frame threads. Preserve the default allocator's stride and
// overread padding, including for reference pictures not presented on screen.
static int shared_frame(AVCodecContext *codec, AVFrame *frame, int flags) {
    SharedVideo *v = codec->opaque;
    int fmt = frame->format;
    if (atomic_load(&v->disabled) || (fmt != AV_PIX_FMT_YUV420P &&
        fmt != AV_PIX_FMT_YUV420P10LE && fmt != AV_PIX_FMT_YUVJ420P))
        return avcodec_default_get_buffer2(codec, frame, flags);
    int width = frame->width, height = frame->height, align[AV_NUM_DATA_POINTERS] = {0};
    avcodec_align_dimensions2(codec, &width, &height, align);
    int stride[4];
    for (;;) {
        if (av_image_fill_linesizes(stride, fmt, width) < 0) return AVERROR(EINVAL);
        if (!(stride[0] % align[0] || stride[1] % align[1] || stride[2] % align[2])) break;
        width += width & -width;
    }
    size_t offsets[4] = {0};
    for (int i = 0; i < 3; ++i) {
        size_t rows = i ? (height + 1) / 2 : height;
        offsets[i + 1] = offsets[i] + FFALIGN(rows * stride[i] + 128, 64);
    }
    for (int i = 0; i < SLOT_COUNT && offsets[3] <= v->max_range; ++i) {
        SharedSlot *slot = &v->slots[i];
        if (atomic_exchange(&slot->busy, 1)) continue;
        if (slot->capacity < offsets[3] && !allocate_slot(v, slot, offsets[3])) {
            free_slot(v->device, slot);
            atomic_store(&slot->busy, 0);
            break;
        }
        frame->buf[0] = av_buffer_create(slot->base, offsets[3], return_slot, slot, 0);
        if (!frame->buf[0]) {
            atomic_store(&slot->busy, 0);
            return AVERROR(ENOMEM);
        }
        for (int p = 0; p < 3; ++p) {
            frame->data[p] = slot->base + offsets[p];
            frame->linesize[p] = stride[p];
        }
        frame->extended_data = frame->data;
        return 0;
    }
    atomic_store(&v->disabled, 1);
    return avcodec_default_get_buffer2(codec, frame, flags);
}

static const uint32_t vertex_code[] =
#include "yuv.vert.inc"
;
static const uint32_t fragment_code[] =
#include "yuv.frag.inc"
;

static int create_pipeline(SharedVideo *v) {
    VkDescriptorSetLayoutBinding binding = {.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
        .descriptorCount = 1, .stageFlags = VK_SHADER_STAGE_FRAGMENT_BIT};
    VkDescriptorSetLayoutCreateInfo bindings = {.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO,
        .bindingCount = 1, .pBindings = &binding};
    VK_TRY(vkCreateDescriptorSetLayout(v->device, &bindings, NULL, &v->bindings));
    VkDescriptorPoolSize size = {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1};
    VkDescriptorPoolCreateInfo pool = {.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO,
        .maxSets = 1, .poolSizeCount = 1, .pPoolSizes = &size};
    VK_TRY(vkCreateDescriptorPool(v->device, &pool, NULL, &v->descriptors));
    VkDescriptorSetAllocateInfo set = {.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO,
        .descriptorPool = v->descriptors, .descriptorSetCount = 1, .pSetLayouts = &v->bindings};
    VK_TRY(vkAllocateDescriptorSets(v->device, &set, &v->set));
    VkPushConstantRange push = {VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(FrameLayout)};
    VkPipelineLayoutCreateInfo layout = {.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO,
        .setLayoutCount = 1, .pSetLayouts = &v->bindings, .pushConstantRangeCount = 1, .pPushConstantRanges = &push};
    VK_TRY(vkCreatePipelineLayout(v->device, &layout, NULL, &v->layout));
    VkPipelineShaderStageCreateInfo stages[2];
    for (int i = 0; i < 2; ++i) {
        VkShaderModuleCreateInfo module = {.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO,
            .codeSize = i ? sizeof(fragment_code) : sizeof(vertex_code),
            .pCode = i ? fragment_code : vertex_code};
        VK_TRY(vkCreateShaderModule(v->device, &module, NULL, &v->modules[i]));
        stages[i] = (VkPipelineShaderStageCreateInfo){.sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO,
            .stage = i ? VK_SHADER_STAGE_FRAGMENT_BIT : VK_SHADER_STAGE_VERTEX_BIT,
            .module = v->modules[i], .pName = "main"};
    }
    VkPipelineVertexInputStateCreateInfo input = {.sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
    VkPipelineInputAssemblyStateCreateInfo assembly = {.sType = VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO,
        .topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST};
    VkViewport viewport = {0, 0, v->extent.width, v->extent.height, 0, 1};
    VkRect2D scissor = {{0, 0}, v->extent};
    VkPipelineViewportStateCreateInfo view = {.sType = VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO,
        .viewportCount = 1, .pViewports = &viewport, .scissorCount = 1, .pScissors = &scissor};
    VkPipelineRasterizationStateCreateInfo raster = {.sType = VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO,
        .lineWidth = 1};
    VkPipelineMultisampleStateCreateInfo samples = {.sType = VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO,
        .rasterizationSamples = VK_SAMPLE_COUNT_1_BIT};
    VkPipelineColorBlendAttachmentState rgba = {.colorWriteMask = 15};
    VkPipelineColorBlendStateCreateInfo blend = {.sType = VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO,
        .attachmentCount = 1, .pAttachments = &rgba};
    VkGraphicsPipelineCreateInfo pipeline = {.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO,
        .stageCount = 2, .pStages = stages, .pVertexInputState = &input, .pInputAssemblyState = &assembly,
        .pViewportState = &view, .pRasterizationState = &raster, .pMultisampleState = &samples,
        .pColorBlendState = &blend, .layout = v->layout, .renderPass = v->pass};
    VK_TRY(vkCreateGraphicsPipelines(v->device, VK_NULL_HANDLE, 1, &pipeline, NULL, &v->pipeline));
    return 1;
}

static int shared_surface(SharedVideo *v, ANativeWindow *window, const AVFrame *frame) {
    v->window = window;
    ANativeWindow_acquire(window);
    v->extent = (VkExtent2D){frame->width, frame->height};
    VkAndroidSurfaceCreateInfoKHR info = {.sType = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR,
        .window = window};
    VK_TRY(vkCreateAndroidSurfaceKHR(v->instance, &info, NULL, &v->surface));
    VkBool32 supported;
    VK_TRY(vkGetPhysicalDeviceSurfaceSupportKHR(v->physical, v->family, v->surface, &supported));
    if (!supported) return 0;
    VkSurfaceCapabilitiesKHR caps;
    VK_TRY(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(v->physical, v->surface, &caps));
    if (!(caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) ||
        v->extent.width > caps.maxImageExtent.width || v->extent.height > caps.maxImageExtent.height ||
        v->extent.width < caps.minImageExtent.width || v->extent.height < caps.minImageExtent.height) return 0;
    VkSurfaceFormatKHR formats[64];
    uint32_t count = 64;
    VK_TRY(vkGetPhysicalDeviceSurfaceFormatsKHR(v->physical, v->surface, &count, formats));
    uint32_t i = 0;
    while (i < count && (formats[i].format != VK_FORMAT_R8G8B8A8_UNORM ||
           formats[i].colorSpace != VK_COLOR_SPACE_SRGB_NONLINEAR_KHR)) i++;
    if (i == count) return 0;
    VkSwapchainCreateInfoKHR swap = {.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR,
        .surface = v->surface, .minImageCount = caps.minImageCount, .imageFormat = formats[i].format,
        .imageColorSpace = formats[i].colorSpace, .imageExtent = v->extent, .imageArrayLayers = 1,
        .imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT, .preTransform = caps.currentTransform,
        .compositeAlpha = caps.supportedCompositeAlpha & -caps.supportedCompositeAlpha,
        .presentMode = VK_PRESENT_MODE_FIFO_KHR, .clipped = VK_TRUE};
    VK_TRY(vkCreateSwapchainKHR(v->device, &swap, NULL, &v->swapchain));
    VkAttachmentDescription attachment = {.format = swap.imageFormat, .samples = VK_SAMPLE_COUNT_1_BIT,
        .loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE, .storeOp = VK_ATTACHMENT_STORE_OP_STORE,
        .stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE, .stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE,
        .finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR};
    VkAttachmentReference color = {0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
    VkSubpassDescription subpass = {.colorAttachmentCount = 1, .pColorAttachments = &color};
    VkRenderPassCreateInfo pass = {.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO,
        .attachmentCount = 1, .pAttachments = &attachment, .subpassCount = 1, .pSubpasses = &subpass};
    VK_TRY(vkCreateRenderPass(v->device, &pass, NULL, &v->pass));
    VkImage images[MAX_IMAGES];
    count = MAX_IMAGES;
    VK_TRY(vkGetSwapchainImagesKHR(v->device, v->swapchain, &count, images));
    VkSemaphoreCreateInfo sem = {.sType = VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
    for (i = 0; i < count; ++i) {
        VkImageViewCreateInfo view = {.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO,
            .image = images[i], .viewType = VK_IMAGE_VIEW_TYPE_2D, .format = swap.imageFormat,
            .subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
        VK_TRY(vkCreateImageView(v->device, &view, NULL, &v->views[i]));
        VkFramebufferCreateInfo target = {.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO,
            .renderPass = v->pass, .attachmentCount = 1, .pAttachments = &v->views[i],
            .width = v->extent.width, .height = v->extent.height, .layers = 1};
        VK_TRY(vkCreateFramebuffer(v->device, &target, NULL, &v->targets[i]));
        VK_TRY(vkCreateSemaphore(v->device, &sem, NULL, &v->ready[i]));
    }
    VK_TRY(vkCreateSemaphore(v->device, &sem, NULL, &v->acquired));
    VkFenceCreateInfo fence = {.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
    VK_TRY(vkCreateFence(v->device, &fence, NULL, &v->fence));
    VkCommandPoolCreateInfo pool = {.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, .queueFamilyIndex = v->family};
    VK_TRY(vkCreateCommandPool(v->device, &pool, NULL, &v->pool));
    VkCommandBufferAllocateInfo cmd = {.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO,
        .commandPool = v->pool, .commandBufferCount = 1};
    VK_TRY(vkAllocateCommandBuffers(v->device, &cmd, &v->cmd));
    return create_pipeline(v);
}

static void shared_disconnect(SharedVideo *v) {
    if (!v->window) return;
    VkDevice d = v->device;
    vkDeviceWaitIdle(d);
    av_buffer_unref(&v->in_flight);
    vkDestroyCommandPool(d, v->pool, NULL);
    vkDestroyFence(d, v->fence, NULL);
    vkDestroySemaphore(d, v->acquired, NULL);
    vkDestroyPipeline(d, v->pipeline, NULL);
    for (int i = 0; i < 2; ++i) vkDestroyShaderModule(d, v->modules[i], NULL);
    vkDestroyPipelineLayout(d, v->layout, NULL);
    vkDestroyDescriptorPool(d, v->descriptors, NULL);
    vkDestroyDescriptorSetLayout(d, v->bindings, NULL);
    for (int i = 0; i < MAX_IMAGES; ++i) {
        vkDestroySemaphore(d, v->ready[i], NULL);
        vkDestroyFramebuffer(d, v->targets[i], NULL);
        vkDestroyImageView(d, v->views[i], NULL);
    }
    vkDestroyRenderPass(d, v->pass, NULL);
    vkDestroySwapchainKHR(d, v->swapchain, NULL);
    vkDestroySurfaceKHR(v->instance, v->surface, NULL);
    ANativeWindow_release(v->window);
    v->window = NULL;
}

static void shared_destroy(SharedVideo *v) {
    shared_disconnect(v);
    if (v->device) {
        for (int i = 0; i < SLOT_COUNT; ++i) free_slot(v->device, &v->slots[i]);
        vkDestroyDevice(v->device, NULL);
    }
    if (v->instance) vkDestroyInstance(v->instance, NULL);
}

static SharedSlot *shared_slot(SharedVideo *v, const AVFrame *f) {
    if (!f->buf[0]) return NULL;
    void *owner = av_buffer_get_opaque(f->buf[0]);
    for (int i = 0; i < SLOT_COUNT; ++i)
        if (owner == &v->slots[i]) return &v->slots[i];
    return NULL;
}

static int shared_draw(SharedVideo *v, ANativeWindow *window, AVFrame *f) {
    SharedSlot *slot = shared_slot(v, f);
    if (!slot || f->buf[0]->data != slot->base) return 0;
    if (!v->window && !shared_surface(v, window, f)) return 0;
    if (v->window != window || v->extent.width != f->width || v->extent.height != f->height) return 0;
    int bytes = f->format == AV_PIX_FMT_YUV420P10LE ? 2 : 1;
    float scale = bytes == 2 ? 4 : 1;
    float max = bytes == 2 ? 1023 : 255;
    int full = f->color_range == AVCOL_RANGE_JPEG;
    FrameLayout params = {
        .offsets = {0, 0, 0, bytes},
        .geometry = {(f->width + 1) / 2, (f->height + 1) / 2, 2, 2},
        .range = {full ? 0 : 16 * scale, 1.f / (full ? max : 219 * scale),
                  128 * scale, 1.f / (full ? max : 224 * scale)},
        .krkb = {0.299f, 0.114f}
    };
    if (f->colorspace == AVCOL_SPC_BT709 || (f->colorspace == AVCOL_SPC_UNSPECIFIED && f->height >= 720)) {
        params.krkb[0] = 0.2126f; params.krkb[1] = 0.0722f;
    } else if (f->colorspace == AVCOL_SPC_BT2020_NCL) {
        params.krkb[0] = 0.2627f; params.krkb[1] = 0.0593f;
    }
    for (int i = 0; i < 3; ++i) {
        size_t offset = (uintptr_t)f->data[i] - (uintptr_t)slot->base;
        int w = i ? params.geometry[0] : f->width, h = i ? params.geometry[1] : f->height;
        if (offset >= slot->capacity || offset % bytes || f->linesize[i] < w * bytes ||
            offset + (uint64_t)(h - 1) * f->linesize[i] + w * bytes > slot->capacity) return 0;
        params.offsets[i] = offset;
        params.strides[i] = f->linesize[i];
    }

    // Queue submission makes available host writes visible. Keep a separate
    // FFmpeg ref until the fence signals, including across seek and decoder flush.
    if (v->in_flight) {
        VK_TRY(vkWaitForFences(v->device, 1, &v->fence, VK_TRUE, 1000000000));
        av_buffer_unref(&v->in_flight);
        VK_TRY(vkResetFences(v->device, 1, &v->fence));
    }
    // receive_frame has completed all writes to this picture. Each slot has
    // its own fully mapped allocation, so VK_WHOLE_SIZE covers the final
    // nonCoherentAtomSize boundary without touching another decoded frame.
    if (slot->needs_flush) {
        VkMappedMemoryRange range = {.sType = VK_STRUCTURE_TYPE_MAPPED_MEMORY_RANGE,
            .memory = slot->memory, .offset = 0, .size = VK_WHOLE_SIZE};
        VK_TRY(vkFlushMappedMemoryRanges(v->device, 1, &range));
    }
    uint32_t image;
    VkResult acquire = vkAcquireNextImageKHR(v->device, v->swapchain, 1000000000,
                                              v->acquired, VK_NULL_HANDLE, &image);
    if (acquire != VK_SUCCESS && acquire != VK_SUBOPTIMAL_KHR) return 0;
    VkDescriptorBufferInfo buffer = {slot->buffer, 0, slot->capacity};
    VkWriteDescriptorSet write = {.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET,
        .dstSet = v->set, .descriptorCount = 1, .descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
        .pBufferInfo = &buffer};
    vkUpdateDescriptorSets(v->device, 1, &write, 0, NULL);
    VK_TRY(vkResetCommandPool(v->device, v->pool, 0));
    VkCommandBufferBeginInfo begin = {.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO,
        .flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT};
    VK_TRY(vkBeginCommandBuffer(v->cmd, &begin));
    VkRenderPassBeginInfo pass = {.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO,
        .renderPass = v->pass, .framebuffer = v->targets[image], .renderArea = {{0, 0}, v->extent}};
    vkCmdBeginRenderPass(v->cmd, &pass, VK_SUBPASS_CONTENTS_INLINE);
    vkCmdBindPipeline(v->cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, v->pipeline);
    vkCmdBindDescriptorSets(v->cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, v->layout, 0, 1, &v->set, 0, NULL);
    vkCmdPushConstants(v->cmd, v->layout, VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(params), &params);
    vkCmdDraw(v->cmd, 3, 1, 0, 0);
    vkCmdEndRenderPass(v->cmd);
    VK_TRY(vkEndCommandBuffer(v->cmd));
    v->in_flight = av_buffer_ref(f->buf[0]);
    if (!v->in_flight) return 0;
    VkPipelineStageFlags stage = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT;
    VkSubmitInfo submit = {.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO, .waitSemaphoreCount = 1,
        .pWaitSemaphores = &v->acquired, .pWaitDstStageMask = &stage, .commandBufferCount = 1,
        .pCommandBuffers = &v->cmd, .signalSemaphoreCount = 1, .pSignalSemaphores = &v->ready[image]};
    VK_TRY(vkQueueSubmit(v->queue, 1, &submit, v->fence));
    VkPresentInfoKHR present = {.sType = VK_STRUCTURE_TYPE_PRESENT_INFO_KHR, .waitSemaphoreCount = 1,
        .pWaitSemaphores = &v->ready[image], .swapchainCount = 1, .pSwapchains = &v->swapchain,
        .pImageIndices = &image};
    VkResult result = vkQueuePresentKHR(v->queue, &present);
    if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR) return 0;
    atomic_fetch_add(&shared_frames, 1);
    return 1;
}
