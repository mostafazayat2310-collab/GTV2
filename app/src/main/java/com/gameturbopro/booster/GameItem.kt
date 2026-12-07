package com.gameturbopro.booster

import android.graphics.drawable.Drawable

data class GameItem(
    val name: String,
    val packageName: String,
    val icon: Drawable,
    val isDetectedGame: Boolean
)
