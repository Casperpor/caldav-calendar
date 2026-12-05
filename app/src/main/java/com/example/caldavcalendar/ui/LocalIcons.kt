package com.example.caldavcalendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.example.caldavcalendar.R

/**
 * Собственный набор иконок вместо material-icons-extended.
 * Библиотека тянет ~3 МБ, а набор приложения — десяток глифов.
 */
object LocalIcons {
    val Add: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_add)

    val Menu: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_menu)

    val ArrowBack: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_back)

    val Settings: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_settings)

    val CalendarMonth: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_calendar_month)

    val AccountCircle: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_account)

    val Edit: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_edit)

    val Delete: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_delete)

    val Refresh: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_refresh)
}