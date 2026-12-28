package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.util.Log
import com.rinwave.media3.usershader.ShaderDocument
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.UserShaderStore
import java.io.File

/**
 * Loads an explicit [UpscaleProfile.shaderChain] into one merged [ShaderDocument]
 * for the generic runtime. A chain name resolves to an imported file first
 * (the directory shared with engine-mpv, [UserShaderStore.RELATIVE_DIR]), then
 * to a vendored asset from the [BundledShaders] registry — so an import can
 * shadow a bundled shader of the same name.
 */
internal object UserShaderChain {

    /**
     * The merged [document] of a chain. [owners] maps a param name to the only file that declares
     * it (`file to default`): its value can be passed to the effect by name and changed live.
     * A name shared by several files is pinned per file inside the document instead.
     */
    class Loaded(val document: ShaderDocument, private val owners: Map<String, Pair<String, Float>>) {

        /** Values of the params addressed by name, defaults included. */
        fun values(profile: UpscaleProfile): Map<String, Float> = owners.mapValues { (name, owner) ->
            val (file, default) = owner
            profile.shaderParams[file]?.get(name) ?: default
        }

        /** Overrides built into the document, one entry per file of the chain. */
        fun pinned(profile: UpscaleProfile): List<Map<String, Float>> = pinned(profile, owners.keys)
    }

    /** Null — no custom chain, or it failed to load (falls back to the standard path). */
    fun load(context: Context, profile: UpscaleProfile): Loaded? {
        if (profile.shaderChain.isEmpty()) return null
        return runCatching {
            merge(profile, profile.shaderChain.map { readDocument(context, it) })
        }.onSuccess {
            Log.i(TAG, "custom chain ${profile.shaderChain} → ${it.document.passCount} passes")
        }.onFailure {
            Log.w(TAG, "custom shader chain '${profile.shaderChain}' failed to load: ${it.message}")
        }.getOrNull()
    }

    /** [documents] are the parsed files of [UpscaleProfile.shaderChain], in its order. */
    fun merge(profile: UpscaleProfile, documents: List<ShaderDocument>): Loaded {
        val declarations = profile.shaderChain.zip(documents).distinctBy { (file, _) -> file }
            .flatMap { (file, document) -> document.params.map { Triple(it.name, file, it.defaultValue) } }
        val owners = declarations.groupBy { (name, _, _) -> name }
            .mapNotNull { (name, declared) ->
                declared.singleOrNull()?.let { (_, file, default) -> name to (file to default) }
            }
            .toMap()
        return Loaded(ShaderDocument.merge(documents, pinned(profile, owners.keys)), owners)
    }

    private fun pinned(profile: UpscaleProfile, byName: Set<String>): List<Map<String, Float>> =
        profile.shaderChain.map { file -> profile.shaderParams[file].orEmpty() - byName }

    /**
     * Loads one shader by chain name (imported first, bundled second) for the
     * parametric chain; null — unavailable or broken (the pass is skipped).
     */
    fun loadByName(context: Context, name: String): ShaderDocument? = runCatching {
        readDocument(context, name)
    }.onFailure {
        Log.w(TAG, "shader '$name' failed to load: ${it.message}")
    }.getOrNull()

    private fun readDocument(context: Context, name: String): ShaderDocument {
        val imported = File(File(context.filesDir, UserShaderStore.RELATIVE_DIR), name)
        if (imported.isFile) {
            // Importing a file under the same name again changes its version.
            val version = "${imported.lastModified()}:${imported.length()}"
            return ShaderDocumentCache.shared.get(imported.path, version) { imported.readText() }
        }
        val bundled = BundledShaders.byFileName(name)
            ?: throw IllegalArgumentException("shader '$name' is neither imported nor bundled")
        return readAsset(context, bundled.assetPath)
    }

    /** A vendored shader; assets never change while the app runs. */
    fun readAsset(context: Context, path: String): ShaderDocument = ShaderDocumentCache.shared.get("asset:$path") {
        context.assets.open(path).bufferedReader().use { it.readText() }
    }

    private const val TAG = "UserShaderChain"
}
