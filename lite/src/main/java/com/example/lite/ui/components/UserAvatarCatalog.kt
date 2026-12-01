package com.example.lite.ui.components

import androidx.annotation.DrawableRes
import com.example.lite.R

data class UserAvatarOption(
    val index: Int,
    @DrawableRes val drawableRes: Int,
    val label: String
)

object UserAvatarCatalog {
    const val DEFAULT_AVATAR_INDEX = 4

    val defaultAvatar = UserAvatarOption(
        index = DEFAULT_AVATAR_INDEX,
        drawableRes = R.drawable.img_avatar_05_1795273340360,
        label = "DJ Panda"
    )

    val avatars: List<UserAvatarOption> = listOf(defaultAvatar)

    fun getDrawableRes(@Suppress("UNUSED_PARAMETER") index: Int): Int {
        return defaultAvatar.drawableRes
    }
}
