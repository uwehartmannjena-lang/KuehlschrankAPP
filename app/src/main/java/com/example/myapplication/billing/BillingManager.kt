// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
package com.example.myapplication.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class SubscriptionStatus {
    TRIAL,
    ACTIVE,
    EXPIRED
}

class BillingManager(
    private val context: Context,
    private val coroutineScope: CoroutineScope
) : PurchasesUpdatedListener {

    companion object {
        private const val PREFS_NAME = "foodradar_billing_prefs"
        private const val KEY_TRIAL_START = "trial_start_timestamp"
        private const val KEY_IS_SUBSCRIBED = "is_subscribed_cached"
        private const val KEY_STATUS = "subscription_status_cached"
        const val TRIAL_PERIOD_DAYS = 14L
        const val SUB_PRODUCT_ID = "pro_subscription_monthly"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _subscriptionStatus = MutableStateFlow(SubscriptionStatus.TRIAL)
    val subscriptionStatus: StateFlow<SubscriptionStatus> = _subscriptionStatus

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed

    private val _subscriptionDetails = MutableStateFlow<ProductDetails?>(null)
    val subscriptionDetails: StateFlow<ProductDetails?> = _subscriptionDetails

    private lateinit var billingClient: BillingClient
    private var reconnectAttempts = 0
    private val maxReconnectAttempts = 3

    init {
        initLocalStatus()
    }

    private fun initLocalStatus() {
        val cachedIsSubscribed = prefs.getBoolean(KEY_IS_SUBSCRIBED, false)
        if (cachedIsSubscribed) {
            _isSubscribed.value = true
            _subscriptionStatus.value = SubscriptionStatus.ACTIVE
            return
        }

        var trialStart = prefs.getLong(KEY_TRIAL_START, 0L)
        val now = System.currentTimeMillis()
        val trialDurationMillis = TRIAL_PERIOD_DAYS * 24L * 60L * 60L * 1000L

        if (trialStart == 0L) {
            // Erster Start: Uhr einmalig starten
            trialStart = now
            prefs.edit().putLong(KEY_TRIAL_START, trialStart).apply()
            _subscriptionStatus.value = SubscriptionStatus.TRIAL
        } else if ((now - trialStart) > trialDurationMillis) {
            // 14 Tage sind vorbei: Testzeit beenden
            _subscriptionStatus.value = SubscriptionStatus.EXPIRED
        } else {
            // Testzeit läuft noch
            _subscriptionStatus.value = SubscriptionStatus.TRIAL
        }
        _isSubscribed.value = false
    }

    fun getRemainingTrialDays(): Int {
        val trialStart = prefs.getLong(KEY_TRIAL_START, System.currentTimeMillis())
        val trialDurationMillis = TRIAL_PERIOD_DAYS * 24L * 60L * 60L * 1000L
        val elapsedMillis = System.currentTimeMillis() - trialStart
        val remainingMillis = trialDurationMillis - elapsedMillis
        return if (remainingMillis > 0) {
            (remainingMillis / (24L * 60L * 60L * 1000L)).toInt() + 1
        } else {
            0
        }
    }

    fun startConnection() {
        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .build()

        connectToPlayBilling()
    }

    private fun connectToPlayBilling() {
        if (!::billingClient.isInitialized) return

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    reconnectAttempts = 0
                    Log.d("BillingManager", "Billing setup finished successfully")
                    queryPurchases()
                    queryProductDetails()
                } else {
                    Log.w(
                        "BillingManager",
                        "Billing setup failed with code ${billingResult.responseCode}: ${billingResult.debugMessage}"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                if (reconnectAttempts < maxReconnectAttempts) {
                    reconnectAttempts++
                    Log.w("BillingManager", "Billing service disconnected. Retry attempt $reconnectAttempts/$maxReconnectAttempts")
                    connectToPlayBilling()
                } else {
                    Log.e("BillingManager", "Billing service disconnected. Max retry attempts reached.")
                }
            }
        })
    }

    fun queryPurchases() {
        if (!::billingClient.isInitialized || !billingClient.isReady) {
            Log.w("BillingManager", "BillingClient is not ready for queryPurchases")
            return
        }

        coroutineScope.launch {
            try {
                val params = QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()

                val purchasesResult = billingClient.queryPurchasesAsync(params)
                if (purchasesResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    processPurchases(purchasesResult.purchasesList)
                } else {
                    Log.w(
                        "BillingManager",
                        "Query purchases failed with code ${purchasesResult.billingResult.responseCode}: ${purchasesResult.billingResult.debugMessage}"
                    )
                }
            } catch (e: Exception) {
                Log.e("BillingManager", "Error querying purchases", e)
            }
        }
    }

    private fun queryProductDetails() {
        if (!::billingClient.isInitialized || !billingClient.isReady) {
            Log.w("BillingManager", "BillingClient is not ready for queryProductDetails")
            return
        }

        val queryProductDetailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(SUB_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()

        billingClient.queryProductDetailsAsync(queryProductDetailsParams) { billingResult, queryProductDetailsResult ->
            val productDetailsList = queryProductDetailsResult.productDetailsList
            when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    if (productDetailsList.isNotEmpty()) {
                        _subscriptionDetails.value = productDetailsList.first()
                        Log.d("BillingManager", "Fetched product details successfully: ${productDetailsList.first()}")
                    } else {
                        Log.w("BillingManager", "Product details list is empty for SKU: $SUB_PRODUCT_ID")
                    }
                }
                BillingClient.BillingResponseCode.ITEM_UNAVAILABLE,
                BillingClient.BillingResponseCode.DEVELOPER_ERROR -> {
                    Log.w(
                        "BillingManager",
                        "Product details unavailable (code ${billingResult.responseCode}: ${billingResult.debugMessage})."
                    )
                }
                else -> {
                    Log.e(
                        "BillingManager",
                        "Failed to query product details (code ${billingResult.responseCode}: ${billingResult.debugMessage})"
                    )
                }
            }
        }
    }

    fun launchBillingFlow(activity: Activity) {
        val productDetails = _subscriptionDetails.value ?: return
        val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken ?: return

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(productDetails)
                .setOfferToken(offerToken)
                .build()
        )

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        billingClient.launchBillingFlow(activity, billingFlowParams)
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            processPurchases(purchases)
        } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            Log.i("BillingManager", "User canceled purchase")
        } else {
            Log.e("BillingManager", "Purchase failed: ${billingResult.responseCode}")
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        var hasActiveSub = false
        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                if (purchase.products.contains(SUB_PRODUCT_ID)) {
                    hasActiveSub = true
                    if (!purchase.isAcknowledged) {
                        acknowledgePurchase(purchase.purchaseToken)
                    }
                }
            }
        }
        _isSubscribed.value = hasActiveSub
        if (hasActiveSub) {
            _subscriptionStatus.value = SubscriptionStatus.ACTIVE
            prefs.edit()
                .putBoolean(KEY_IS_SUBSCRIBED, true)
                .putString(KEY_STATUS, SubscriptionStatus.ACTIVE.name)
                .apply()
        } else {
            // FIX: Bei negativer Kaufabfrage den Abo-Cache löschen, BEVOR initLocalStatus() den Zustand berechnet
            prefs.edit().remove(KEY_IS_SUBSCRIBED).apply()
            initLocalStatus()
            prefs.edit()
                .putBoolean(KEY_IS_SUBSCRIBED, false)
                .putString(KEY_STATUS, _subscriptionStatus.value.name)
                .apply()
        }
    }

    private fun acknowledgePurchase(purchaseToken: String) {
        val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()

        billingClient.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                _isSubscribed.value = true
                _subscriptionStatus.value = SubscriptionStatus.ACTIVE
                prefs.edit()
                    .putBoolean(KEY_IS_SUBSCRIBED, true)
                    .putString(KEY_STATUS, SubscriptionStatus.ACTIVE.name)
                    .apply()
            }
        }
    }
}
