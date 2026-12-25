package com.rinwave.sakuro.core.designsystem

import com.rinwave.sakuro.core.designsystem.resources.Res
import com.rinwave.sakuro.core.designsystem.resources.designsystem_back
import com.rinwave.sakuro.core.designsystem.resources.designsystem_cancel
import com.rinwave.sakuro.core.designsystem.resources.designsystem_close
import com.rinwave.sakuro.core.designsystem.resources.designsystem_delete
import com.rinwave.sakuro.core.designsystem.resources.designsystem_edit
import com.rinwave.sakuro.core.designsystem.resources.designsystem_password
import com.rinwave.sakuro.core.designsystem.resources.designsystem_refresh
import com.rinwave.sakuro.core.designsystem.resources.designsystem_reset
import com.rinwave.sakuro.core.designsystem.resources.designsystem_retry
import com.rinwave.sakuro.core.designsystem.resources.designsystem_save
import org.jetbrains.compose.resources.StringResource

/** Labels of the common actions and fields, so that every feature words and translates them the same way. */
object SakuroStrings {
    val back: StringResource get() = Res.string.designsystem_back
    val close: StringResource get() = Res.string.designsystem_close
    val cancel: StringResource get() = Res.string.designsystem_cancel
    val delete: StringResource get() = Res.string.designsystem_delete
    val edit: StringResource get() = Res.string.designsystem_edit
    val save: StringResource get() = Res.string.designsystem_save
    val retry: StringResource get() = Res.string.designsystem_retry
    val reset: StringResource get() = Res.string.designsystem_reset
    val refresh: StringResource get() = Res.string.designsystem_refresh
    val password: StringResource get() = Res.string.designsystem_password
}
