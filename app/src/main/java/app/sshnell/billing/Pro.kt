package app.sshnell.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What SSHnell Pro offers. Everything in the app today is free (unlimited sessions, split screen, widgets);
 * premium features such as SFTP are added here as they ship, and all of them are granted by the same one-time
 * "SSHnell Pro" purchase.
 */
enum class ProFeature(val title: String, val description: String) {
    SUPPORT_DEVELOPMENT("Support development", "Keep SSHnell free, open source and private for everyone."),
    PRIORITY_SUPPORT("Priority support and feature requests", "Your bug reports and ideas go to the front of the queue."),
    ADVANCED_FEATURES("SFTP and advanced features", "Coming to Pro. One small payment now covers every future Pro feature."),
}

data class ProState(
    val isPro: Boolean = false,
    /** Localised price from Google Play, e.g. "€4.99"; null until loaded or if billing is unavailable. */
    val price: String? = null,
    val billingAvailable: Boolean = false,
    /** A purchase is waiting for payment (e.g. cash at a shop); Pro unlocks when it completes. */
    val pending: Boolean = false,
    val message: String? = null,
)

/**
 * Freemium entitlements backed by Google Play Billing.
 *
 * Free: every current feature, unlimited sessions and widgets. Pro (one-time purchase [PRODUCT_ID]):
 * supports development and unlocks every future [ProFeature] (SFTP first). The entitlement is cached locally so Pro keeps working offline and is
 * re-checked against Play on every start (refunds revoke it).
 */
object Pro {
    /** One-time product to create in Play Console (Monetize > Products > One-time products). */
    const val PRODUCT_ID = "sshnell_pro"

    private const val TAG = "SSHnellPro"
    private const val PREFS = "pro"
    private const val KEY_PRO = "unlocked"

    private val _state = MutableStateFlow(ProState())
    val state: StateFlow<ProState> = _state.asStateFlow()

    val isPro: Boolean get() = forceForTesting ?: _state.value.isPro
    fun has(@Suppress("UNUSED_PARAMETER") feature: ProFeature): Boolean = isPro

    /** Screenshot/instrumentation tests can force the tier without a Play purchase. */
    @VisibleForTesting
    @Volatile
    var forceForTesting: Boolean? = null
        set(value) {
            field = value
            if (value != null) _state.update { it.copy(isPro = value) }
        }

    private lateinit var appContext: Context
    private var client: BillingClient? = null
    private var product: ProductDetails? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val cached = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PRO, false)
        _state.update { it.copy(isPro = forceForTesting ?: cached) }
        connect()
    }

    private fun connect() {
        val c = client ?: BillingClient.newBuilder(appContext)
            .setListener { result, purchases -> onPurchasesUpdated(result, purchases) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
            .also { client = it }
        runCatching {
            c.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                    _state.update { it.copy(billingAvailable = ok) }
                    if (ok) {
                        refreshPurchases()
                        loadProduct()
                    } else {
                        Log.i(TAG, "Billing unavailable: ${result.responseCode} ${result.debugMessage}")
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.update { it.copy(billingAvailable = false) }
                }
            })
        }.onFailure { Log.w(TAG, "Billing connection failed", it) }
    }

    private fun loadProduct() {
        val c = client ?: return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            ).build()
        c.queryProductDetailsAsync(params) { result, details ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val pd = details.productDetailsList.firstOrNull { it.productId == PRODUCT_ID } ?: return@queryProductDetailsAsync
            product = pd
            _state.update { it.copy(price = pd.oneTimePurchaseOfferDetails?.formattedPrice) }
        }
    }

    /** Re-reads owned purchases from Play (also used by "Restore purchase"). */
    fun refreshPurchases(onDone: ((Boolean) -> Unit)? = null) {
        val c = client
        if (c == null || !c.isReady) {
            onDone?.invoke(false)
            if (c == null && ::appContext.isInitialized) connect()
            return
        }
        c.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        ) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) { onDone?.invoke(false); return@queryPurchasesAsync }
            val mine = purchases.filter { PRODUCT_ID in it.products }
            val owned = mine.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            val pending = mine.any { it.purchaseState == Purchase.PurchaseState.PENDING }
            mine.forEach { acknowledgeIfNeeded(it) }
            setPro(owned, pending)
            onDone?.invoke(true)
        }
    }

    /** Starts the Google Play purchase sheet. Returns false (with a message in [state]) if it can't. */
    fun purchase(activity: Activity): Boolean {
        val c = client
        val pd = product
        if (c == null || !c.isReady || pd == null) {
            _state.update {
                it.copy(message = if (c?.isReady == true) "SSHnell Pro isn't available right now. Try again later."
                else "Google Play isn't available. Install SSHnell from Google Play to upgrade.")
            }
            if (c != null && c.isReady) loadProduct() else connect()
            return false
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build())
            ).build()
        val result = c.launchBillingFlow(activity, params)
        return result.responseCode == BillingClient.BillingResponseCode.OK
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val mine = purchases.orEmpty().filter { PRODUCT_ID in it.products }
                mine.forEach { acknowledgeIfNeeded(it) }
                val owned = mine.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                val pending = mine.any { it.purchaseState == Purchase.PurchaseState.PENDING }
                if (owned || pending) setPro(owned || _state.value.isPro, pending && !owned)
                if (owned) _state.update { it.copy(message = "Thanks for supporting SSHnell! Pro is unlocked.") }
                else if (pending) _state.update { it.copy(message = "Your purchase is pending. Pro unlocks as soon as the payment completes.") }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refreshPurchases()
            BillingClient.BillingResponseCode.USER_CANCELED -> {}
            else -> _state.update { it.copy(message = "Purchase failed (${result.debugMessage.ifBlank { "code ${result.responseCode}" }}).") }
        }
    }

    private fun acknowledgeIfNeeded(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED || p.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
        client?.acknowledgePurchase(params) { r ->
            if (r.responseCode != BillingClient.BillingResponseCode.OK) Log.w(TAG, "Acknowledge failed: ${r.debugMessage}")
        }
    }

    private fun setPro(owned: Boolean, pending: Boolean) {
        if (forceForTesting != null) return
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PRO, owned).apply()
        _state.update { it.copy(isPro = owned, pending = pending) }
    }
}
