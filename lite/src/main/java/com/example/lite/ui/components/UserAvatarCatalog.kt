package com.example.lite.ui.components

import androidx.annotation.DrawableRes
import com.example.lite.R

data class UserAvatarOption(
    val index: Int,
    @param:DrawableRes val drawableRes: Int,
    val label: String
)

object UserAvatarCatalog {
    const val DEFAULT_AVATAR_INDEX = 4

    val defaultAvatar = UserAvatarOption(
        DEFAULT_AVATAR_INDEX,
        R.drawable.img_avatar_05_1795273340360,
        "DJ Panda"
    )

    val avatars: List<UserAvatarOption> = listOf(defaultAvatar)

    fun getDrawableRes(@Suppress("UNUSED_PARAMETER") index: Int = DEFAULT_AVATAR_INDEX): Int {
        return defaultAvatar.drawableRes
    }
}
