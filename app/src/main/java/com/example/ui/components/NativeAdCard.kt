package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView

private const val NATIVE_AD_TAG = "NativeAdCard"

/**
 * Policy-compliant Google Mobile Ads Native Advanced card rendered inside Compose.
 *
 * Uses a real [NativeAdView] root, clear "Ad" attribution badge, top-right SDK AdChoices icon,
 * properly sized [MediaView] (>= 120dp height for video eligibility), and 48dp CTA button.
 * Collapses cleanly when no ad has loaded or when loading fails so no empty placeholder box shows.
 */
@Composable
fun NativeAdCard(
    modifier: Modifier = Modifier,
    adUnitId: String = stringResource(R.string.admob_native_ad_unit_id),
    compact: Boolean = false,
    testTag: String = "native_ad_card"
) {
    if (LocalInspectionMode.current) return

    val context = LocalContext.current
    var loadedNativeAd by remember(adUnitId) { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(context, adUnitId) {
        var isDisposed = false
        var currentAd: NativeAd? = null
        val activity = context.findActivity()

        val adLoader = AdLoader.Builder(context, adUnitId)
            .forNativeAd { nativeAd ->
                val activityDestroyed = activity != null && (activity.isDestroyed || activity.isFinishing)
                if (isDisposed || activityDestroyed) {
                    nativeAd.destroy()
                    return@forNativeAd
                }
                currentAd?.destroy()
                currentAd = nativeAd
                loadedNativeAd = nativeAd
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.w(NATIVE_AD_TAG, "Native ad failed to load (${adError.code}): ${adError.message}")
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .setRequestMultipleImages(false)
                    .build()
            )
            .build()

        runCatching {
            adLoader.loadAd(AdRequest.Builder().build())
        }.onFailure { err ->
            Log.w(NATIVE_AD_TAG, "Unable to initiate native ad load", err)
        }

        onDispose {
            isDisposed = true
            currentAd?.destroy()
            currentAd = null
            loadedNativeAd = null
        }
    }

    val nativeAd = loadedNativeAd
    val headlineColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val ctaContainerColor = MaterialTheme.colorScheme.primary.toArgb()
    val ctaContentColor = MaterialTheme.colorScheme.onPrimary.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outline

    AnimatedVisibility(
        visible = nativeAd != null,
        enter = fadeIn()
    ) {
        if (nativeAd != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = surfaceColor,
                border = BorderStroke(1.dp, borderColor),
                shadowElevation = if (compact) 1.dp else 2.dp,
                modifier = modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        LayoutInflater.from(ctx).inflate(R.layout.native_ad_card, null, false) as NativeAdView
                    },
                    update = { adView ->
                        bindNativeAdView(
                            adView = adView,
                            nativeAd = nativeAd,
                            compact = compact,
                            headlineColor = headlineColor,
                            bodyColor = bodyColor,
                            ctaContainerColor = ctaContainerColor,
                            ctaContentColor = ctaContentColor
                        )
                    }
                )
            }
        }
    }
}

private fun bindNativeAdView(
    adView: NativeAdView,
    nativeAd: NativeAd,
    compact: Boolean,
    headlineColor: Int,
    bodyColor: Int,
    ctaContainerColor: Int,
    ctaContentColor: Int
) {
    val sponsoredView = adView.findViewById<TextView>(R.id.ad_sponsored_label)
    val headlineView = adView.findViewById<TextView>(R.id.ad_headline)
    val bodyView = adView.findViewById<TextView>(R.id.ad_body)
    val iconView = adView.findViewById<ImageView>(R.id.ad_app_icon)
    val advertiserView = adView.findViewById<TextView>(R.id.ad_advertiser)
    val starsView = adView.findViewById<RatingBar>(R.id.ad_stars)
    val mediaView = adView.findViewById<MediaView>(R.id.ad_media)
    val metaRow = adView.findViewById<LinearLayout>(R.id.ad_meta_row)
    val storeView = adView.findViewById<TextView>(R.id.ad_store)
    val priceView = adView.findViewById<TextView>(R.id.ad_price)
    val ctaView = adView.findViewById<Button>(R.id.ad_call_to_action)

    adView.headlineView = headlineView
    adView.bodyView = bodyView
    adView.iconView = iconView
    adView.advertiserView = advertiserView
    adView.starRatingView = starsView
    adView.mediaView = mediaView
    adView.storeView = storeView
    adView.priceView = priceView
    adView.callToActionView = ctaView

    sponsoredView.setTextColor(bodyColor)

    headlineView.text = nativeAd.headline.orEmpty()
    headlineView.setTextColor(headlineColor)

    if (!nativeAd.body.isNullOrBlank()) {
        bodyView.text = nativeAd.body
        bodyView.setTextColor(bodyColor)
        bodyView.maxLines = if (compact) 2 else 3
        bodyView.visibility = View.VISIBLE
    } else {
        bodyView.visibility = View.GONE
    }

    val icon = nativeAd.icon
    if (icon != null) {
        iconView.setImageDrawable(icon.drawable)
        iconView.visibility = View.VISIBLE
    } else {
        iconView.visibility = View.GONE
    }

    if (!nativeAd.advertiser.isNullOrBlank()) {
        advertiserView.text = nativeAd.advertiser
        advertiserView.setTextColor(bodyColor)
        advertiserView.visibility = View.VISIBLE
    } else {
        advertiserView.visibility = View.GONE
    }

    val starRating = nativeAd.starRating
    if (starRating != null && starRating > 0.0) {
        starsView.rating = starRating.toFloat()
        starsView.visibility = View.VISIBLE
    } else {
        starsView.visibility = View.GONE
    }

    val mediaContent = nativeAd.mediaContent
    if (mediaContent != null && (mediaContent.hasVideoContent() || mediaContent.mainImage != null)) {
        mediaView.mediaContent = mediaContent
        mediaView.setImageScaleType(ImageView.ScaleType.CENTER_CROP)
        val heightDp = if (compact) 128f else 172f
        val heightPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            heightDp,
            adView.resources.displayMetrics
        ).toInt()
        val lp = mediaView.layoutParams ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
        if (lp.height != heightPx) {
            lp.height = heightPx
            mediaView.layoutParams = lp
        }
        mediaView.visibility = View.VISIBLE
    } else {
        mediaView.visibility = View.GONE
    }

    val hasStore = !nativeAd.store.isNullOrBlank()
    val hasPrice = !nativeAd.price.isNullOrBlank()
    if (hasStore || hasPrice) {
        metaRow.visibility = View.VISIBLE
        if (hasStore) {
            storeView.text = nativeAd.store
            storeView.setTextColor(bodyColor)
            storeView.visibility = View.VISIBLE
        } else {
            storeView.visibility = View.GONE
        }
        if (hasPrice) {
            priceView.text = nativeAd.price
            priceView.visibility = View.VISIBLE
        } else {
            priceView.visibility = View.GONE
        }
    } else {
        metaRow.visibility = View.GONE
    }

    if (!nativeAd.callToAction.isNullOrBlank()) {
        ctaView.text = nativeAd.callToAction
        ctaView.setTextColor(ctaContentColor)
        val cornerPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            10f,
            adView.resources.displayMetrics
        )
        ctaView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx
            setColor(ctaContainerColor)
        }
        ctaView.visibility = View.VISIBLE
    } else {
        ctaView.visibility = View.GONE
    }

    // Always invoke setNativeAd last after populating and registering all asset views.
    adView.setNativeAd(nativeAd)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
