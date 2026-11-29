package com.walletto.mt.core.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

object IconCatalog {
    data class IconChoice(val key: String, val label: String, val icon: ImageVector)

    val allIcons: List<IconChoice> = listOf(
        IconChoice("wallet", "Wallet", Icons.Filled.AccountBalanceWallet),
        IconChoice("bank", "Bank", Icons.Filled.AccountBalance),
        IconChoice("cash", "Cash", Icons.Filled.Payments),
        IconChoice("barber", "Barber", Icons.Filled.ContentCut),
        IconChoice("freelance", "Freelance", Icons.Filled.Computer),
        IconChoice("design", "Design", Icons.Filled.Brush),
        IconChoice("photo", "Photo", Icons.Filled.CameraAlt),
        IconChoice("teaching", "Teaching", Icons.Filled.School),
        IconChoice("business", "Business", Icons.Filled.Storefront),
        IconChoice("salary", "Salary", Icons.Filled.Work),
        IconChoice("food", "Food", Icons.Filled.Restaurant),
        IconChoice("travel", "Travel", Icons.Filled.Flight),
        IconChoice("shopping", "Shopping", Icons.Filled.ShoppingBag),
        IconChoice("movie", "Fun", Icons.Filled.Movie),
        IconChoice("transport", "Transport", Icons.Filled.DirectionsBus),
        IconChoice("car", "Car", Icons.Filled.DirectionsCar),
        IconChoice("internet", "Internet", Icons.Filled.Wifi),
        IconChoice("personal", "Personal", Icons.Filled.Person),
        IconChoice("health", "Health", Icons.Filled.LocalHospital),
        IconChoice("emergency", "Emergency", Icons.Filled.HealthAndSafety),
        IconChoice("laptop", "Laptop", Icons.Filled.LaptopMac),
        IconChoice("phone", "Phone", Icons.Filled.PhoneAndroid),
        IconChoice("savings", "Savings", Icons.Filled.Savings),
        IconChoice("home", "Home", Icons.Filled.Home),
        IconChoice("clothing", "Clothing", Icons.Filled.Checkroom),
        IconChoice("star", "Star", Icons.Filled.Star),
        IconChoice("folder", "Folder", Icons.Filled.Folder)
    )

    val colorHexOptions: List<String> = listOf(
        "#00B04F",
        "#19D46A",
        "#26A69A",
        "#42A5F5",
        "#5C6BC0",
        "#AB47BC",
        "#EC407A",
        "#EF5350",
        "#FF7043",
        "#F5A623",
        "#8D6E63",
        "#78909C"
    )

    fun iconForKey(key: String): ImageVector =
        allIcons.firstOrNull { it.key == key }?.icon ?: Icons.Filled.Folder

    fun colorFromHex(hex: String, fallback: Color = WallettoColors.PrimaryGreen): Color {
        return try {
            val clean = hex.removePrefix("#")
            val argb = when (clean.length) {
                6 -> "FF$clean".toLong(16)
                8 -> clean.toLong(16)
                else -> return fallback
            }
            Color(argb)
        } catch (_: Exception) {
            fallback
        }
    }
}
