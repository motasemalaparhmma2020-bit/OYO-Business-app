package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oyoplast.myoyobusinessapp.model.Product
import com.oyoplast.myoyobusinessapp.resources.Res
import com.oyoplast.myoyobusinessapp.resources.brown_sugar
import com.oyoplast.myoyobusinessapp.resources.fine_sugar
import com.oyoplast.myoyobusinessapp.resources.flour
import com.oyoplast.myoyobusinessapp.resources.milk
import com.oyoplast.myoyobusinessapp.resources.oil
import com.oyoplast.myoyobusinessapp.resources.rice
import com.oyoplast.myoyobusinessapp.resources.sugar
import com.oyoplast.myoyobusinessapp.resources.sugar_cubes
import com.oyoplast.myoyobusinessapp.resources.tea
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Product artwork shipped with the app.
 *
 * The reference design renders `<img src={p.image} className="size-16 object-contain" />`
 * (pos.tsx:97). Those nine images live in the design's own asset store, so the identical
 * files are bundled here as Compose resources and referenced by [Product.imageUrls].
 */
internal fun productDrawable(key: String): DrawableResource? = when (key) {
    "oil" -> Res.drawable.oil
    "rice" -> Res.drawable.rice
    "sugar" -> Res.drawable.sugar
    "milk" -> Res.drawable.milk
    "flour" -> Res.drawable.flour
    "tea" -> Res.drawable.tea
    "brown_sugar" -> Res.drawable.brown_sugar
    "fine_sugar" -> Res.drawable.fine_sugar
    "sugar_cubes" -> Res.drawable.sugar_cubes
    else -> null
}

/** Image keys offered to the inventory editor, in the reference artwork order. */
internal val ProductImageKeys = listOf(
    "oil", "rice", "sugar", "milk", "flour", "tea", "brown_sugar", "fine_sugar", "sugar_cubes",
)

internal fun Product.imageKey(): String? = imageUrls.firstOrNull()?.takeIf { productDrawable(it) != null }
internal fun Product.customImageRef(): String? = imageUrls.firstOrNull()?.takeIf { productDrawable(it) == null }

/**
 * Renders the product artwork exactly like the reference: a bare, contained image.
 * Products without artwork fall back to the neutral soft box with the box glyph so the
 * grid never collapses.
 */
@Composable
internal fun ProductImage(product: Product, dim: Dp = 64.dp, rounded: Dp = 0.dp,
    glyphSize: Dp = 22.dp) {
    val drawable = product.imageKey()?.let { productDrawable(it) }
    if (drawable != null) {
        val shape = if (rounded > 0.dp) RoundedCornerShape(rounded) else RoundedCornerShape(0.dp)
        Image(painterResource(drawable), contentDescription = product.name,
            modifier = Modifier.size(dim).clip(shape), contentScale = ContentScale.Fit)
    } else {
        val custom = product.customImageRef()
        if (custom != null) {
            ProductImagePreview(custom, Modifier.size(dim).clip(RoundedCornerShape(if (rounded > 0.dp) rounded else 10.dp)))
        } else Box(Modifier.size(dim).clip(RoundedCornerShape(if (rounded > 0.dp) rounded else 10.dp))
            .background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
            Glyph("box", OyoCss.primary, Modifier.size(glyphSize))
        }
    }
}

/**
 * Compact picker over the bundled artwork. Selecting a tile stores its key in
 * [Product.imageUrls], which is the same field the reference design reads as `p.image`.
 */
@Composable
internal fun ProductImagePicker(selected: String?, onPick: (String?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                .background(if (selected == null) OyoCss.primarySoft else OyoCss.muted)
                .clickable(role = Role.Button) { onPick(null) }, contentAlignment = Alignment.Center) {
                Glyph("box", OyoCss.mutedForeground, Modifier.size(22.dp))
            }
        }
        items(ProductImageKeys) { key ->
            val active = key == selected
            val border = if (active) BorderStroke(2.dp, OyoCss.primary) else null
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.card)
                .then(if (border != null) Modifier.border(border, RoundedCornerShape(12.dp)) else Modifier)
                .clickable(role = Role.Button) { onPick(key) }, contentAlignment = Alignment.Center) {
                productDrawable(key)?.let {
                    Image(painterResource(it), contentDescription = key,
                        modifier = Modifier.size(48.dp), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}
