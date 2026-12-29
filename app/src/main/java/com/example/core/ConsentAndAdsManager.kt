package com.example.core

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates Google UMP consent and AdMob initialization using official Google TEST ad unit IDs.
 *
 * Rules enforced:
 * 1. Requests UMP consent info update BEFORE initializing MobileAds or loading ads.
 * 2. Even if consent info update fails (e.g., offline), checks consentInformation.canRequestAds()
 *    and initializes/loads ads ONLY when it returns true.
 * 3. Banner appears on Home screen only; interstitial appears occasionally after closing a PDF.
 */
class ConsentAndAdsManager(private val context: Context) {

    private val isMobileAdsInitialized = AtomicBoolean(false)
    private var consentInformation: ConsentInformation? = null
    private var interstitialAd: InterstitialAd? = null
    private var isLoadingInterstitial = false

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _isPrivacyOptionsRequired = MutableStateFlow(false)
    val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

    fun gatherConsentAndInitialize(activity: Activity) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        consentInformation = info

        val params = ConsentRequestParameters.Builder().build()

        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                    // Consent gathering completed (or not required)
                    updatePrivacyOptionsFlag(info)
                    checkAndInitializeAds(info)
                }
            },
            {
                // Even if consent update fails (e.g., offline), check canRequestAds()
                // and initialize ads ONLY if it returns true.
                updatePrivacyOptionsFlag(info)
                checkAndInitializeAds(info)
            }
        )

        // Check existing consent state from previous session if already allowed
        if (info.canRequestAds()) {
            updatePrivacyOptionsFlag(info)
            checkAndInitializeAds(info)
        }
    }

    private fun updatePrivacyOptionsFlag(info: ConsentInformation) {
        _isPrivacyOptionsRequired.value =
            info.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun checkAndInitializeAds(info: ConsentInformation) {
        val allowed = info.canRequestAds()
        _canRequestAds.value = allowed
        if (!allowed) return

        if (isMobileAdsInitialized.compareAndSet(false, true)) {
            MobileAds.initialize(context) {
                preloadInterstitial()
            }
        } else {
            preloadInterstitial()
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onError: () -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            consentInformation?.let { info ->
                updatePrivacyOptionsFlag(info)
                checkAndInitializeAds(info)
            }
            if (formError != null) {
                onError()
            }
        }
    }

    fun preloadInterstitial() {
        if (!_canRequestAds.value || interstitialAd != null || isLoadingInterstitial) return
        isLoadingInterstitial = true
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            context,
            TEST_INTERSTITIAL_AD_UNIT_ID,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isLoadingInterstitial = false
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoadingInterstitial = false
                    interstitialAd = null
                }
            }
        )
    }

    /**
     * Shows an occasional interstitial strictly after closing a PDF (every 3rd close).
     * Never shown on app launch or while reading.
     */
    fun maybeShowInterstitialAfterPdfClose(activity: Activity, closeCount: Int) {
        if (!_canRequestAds.value) return
        if (closeCount <= 0 || closeCount % INTERSTITIAL_FREQUENCY != 0) {
            preloadInterstitial()
            return
        }
        val ad = interstitialAd
        if (ad == null) {
            preloadInterstitial()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                preloadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                preloadInterstitial()
            }
        }
        interstitialAd = null
        ad.show(activity)
    }

    companion object {
        // Official Google AdMob TEST Ad Unit IDs
        const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
        const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
        const val INTERSTITIAL_FREQUENCY = 3
    }
}
