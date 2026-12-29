package com.kimia.appstore.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

val AppsIcon: ImageVector = ImageVector.Builder(
    name = "KimiaApps",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathData("M4,4h6v6H4V4zM14,4h6v6h-6V4zM4,14h6v6H4v-6zM14,14h6v6h-6v-6z").toNodes(),
    fill = SolidColor(Color.Black),
).build()

val DownloadIcon: ImageVector = ImageVector.Builder(
    name = "KimiaDownload",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathData("M11,3h2v10l3.5,-3.5 1.4,1.4L12,16 6.1,10.9l1.4,-1.4L11,13zM5,19h14v2H5z").toNodes(),
    fill = SolidColor(Color.Black),
).build()

val RefreshIcon: ImageVector = ImageVector.Builder(
    name = "KimiaRefresh",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathData("M12,4V1L8,5l4,4V6c3.3,0 6,2.7 6,6s-2.7,6 -6,6 -6,-2.7 -6,-6H4c0,4.4 3.6,8 8,8s8,-3.6 8,-8 -3.6,-8 -8,-8z").toNodes(),
    fill = SolidColor(Color.Black),
).build()
