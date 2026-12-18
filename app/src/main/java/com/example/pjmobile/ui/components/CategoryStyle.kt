package com.example.pjmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.ui.theme.CatBills
import com.example.pjmobile.ui.theme.CatEducation
import com.example.pjmobile.ui.theme.CatEntertainment
import com.example.pjmobile.ui.theme.CatFood
import com.example.pjmobile.ui.theme.CatHealth
import com.example.pjmobile.ui.theme.CatIncome
import com.example.pjmobile.ui.theme.CatOther
import com.example.pjmobile.ui.theme.CatShopping
import com.example.pjmobile.ui.theme.CatTransport

val Category.icon: ImageVector
    get() = when (this) {
        Category.AN_UONG -> Icons.Rounded.Restaurant
        Category.DI_CHUYEN -> Icons.Rounded.DirectionsCar
        Category.MUA_SAM -> Icons.Rounded.ShoppingBag
        Category.HOA_DON -> Icons.Rounded.Bolt
        Category.GIAI_TRI -> Icons.Rounded.Movie
        Category.HOC_TAP -> Icons.Rounded.School
        Category.SUC_KHOE -> Icons.Rounded.MedicalServices
        Category.THU_NHAP -> Icons.Rounded.AccountBalanceWallet
        Category.KHAC -> Icons.Rounded.Category
    }

val Category.color: Color
    get() = when (this) {
        Category.AN_UONG -> CatFood
        Category.DI_CHUYEN -> CatTransport
        Category.MUA_SAM -> CatShopping
        Category.HOA_DON -> CatBills
        Category.GIAI_TRI -> CatEntertainment
        Category.HOC_TAP -> CatEducation
        Category.SUC_KHOE -> CatHealth
        Category.THU_NHAP -> CatIncome
        Category.KHAC -> CatOther
    }

@Composable
fun CategoryIconBadge(
    category: Category,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
) {
    val accent = category.color
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = category.displayName,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}
