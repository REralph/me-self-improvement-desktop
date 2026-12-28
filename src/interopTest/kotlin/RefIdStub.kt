package com.example.a2.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

// The phone's Reference-mode numbers (RefId.kt) need Android. A phone file drawn by these tests gets this stand-in, which only notes where each numbered thing was put, so a test can find it.
internal val refIdBounds = mutableMapOf<String, Rect>()

internal fun Modifier.refId(id: String): Modifier = onGloballyPositioned { refIdBounds[id] = it.boundsInRoot() }
