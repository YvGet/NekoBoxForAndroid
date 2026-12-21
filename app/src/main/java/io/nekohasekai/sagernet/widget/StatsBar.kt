package io.nekohasekai.sagernet.widget

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.text.format.Formatter
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.whenStarted
import com.google.android.material.bottomappbar.BottomAppBar
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.group.localizedMessage
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.*
import io.nekohasekai.sagernet.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StatsBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
    defStyleAttr: Int = R.attr.bottomAppBarStyle,
) : BottomAppBar(context, attrs, defStyleAttr) {
    private lateinit var statusText: TextView
    private lateinit var txText: TextView
    private lateinit var rxText: TextView
    private lateinit var behavior: YourBehavior

    var allowShow = true
    private var stateGeneration = 0

    override fun getBehavior(): YourBehavior {
        if (!this::behavior.isInitialized) behavior = YourBehavior { allowShow }
        return behavior
    }

    class YourBehavior(val getAllowShow: () -> Boolean) : Behavior() {

        override fun onNestedScroll(
            coordinatorLayout: CoordinatorLayout, child: BottomAppBar, target: View,
            dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int, dyUnconsumed: Int,
            type: Int, consumed: IntArray,
        ) {
            super.onNestedScroll(
                coordinatorLayout,
                child,
                target,
                dxConsumed,
                dyConsumed + dyUnconsumed,
                dxUnconsumed,
                0,
                type,
                consumed
            )
        }

        override fun slideUp(child: BottomAppBar) {
            if (!getAllowShow()) return
            super.slideUp(child)
        }

        override fun slideDown(child: BottomAppBar) {
            if (!getAllowShow()) return
            super.slideDown(child)
        }
    }


    override fun setOnClickListener(l: OnClickListener?) {
        statusText = findViewById(R.id.status)
        txText = findViewById(R.id.tx)
        rxText = findViewById(R.id.rx)
        super.setOnClickListener(l)
    }

    private fun setStatus(text: CharSequence) {
        statusText.text = text
        TooltipCompat.setTooltipText(this, text)
    }

    fun changeState(state: BaseService.State) {
        val activity = context.findActivity() as? MainActivity ?: return
        fun postWhenStarted(what: () -> Unit) = activity.lifecycleScope.launch(Dispatchers.Main) {
            delay(100L)
            activity.whenStarted { what() }
        }
        if (state != BaseService.State.Connected) {
            stateGeneration++
        }
        if ((state == BaseService.State.Connected).also { hideOnScroll = it }) {
            postWhenStarted {
                if (allowShow) performShow()
                setStatus(app.getText(R.string.vpn_connected))
            }
        } else {
            postWhenStarted {
                performHide()
            }
            updateSpeed(0, 0)
            setStatus(
                context.getText(
                    when (state) {
                        BaseService.State.Connecting -> R.string.connecting
                        BaseService.State.Stopping -> R.string.stopping
                        else -> R.string.not_connected
                    }
                )
            )
        }
    }

    @SuppressLint("SetTextI18n")
    fun updateSpeed(txRate: Long, rxRate: Long) {
        txText.text = "▲  ${
            context.getString(
                R.string.speed, Formatter.formatFileSize(context, txRate)
            )
        }"
        rxText.text = "▼  ${
            context.getString(
                R.string.speed, Formatter.formatFileSize(context, rxRate)
            )
        }"
    }

    fun testConnection() {
        val activity = context.findActivity() as? MainActivity ?: return
        val generation = stateGeneration
        isEnabled = false
        setStatus(app.getText(R.string.connection_test_testing))
        runOnDefaultDispatcher {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                val elapsed = activity.urlTest()
                onMainDispatcher {
                    isEnabled = true
                    // A node switch / stop while the test was running owns the
                    // status text now; this result belongs to the old box.
                    if (generation != stateGeneration) {
                        return@onMainDispatcher
                    }
                    if (!DataStore.serviceState.connected) {
                        changeState(DataStore.serviceState)
                        return@onMainDispatcher
                    }
                    setStatus(
                        app.getString(
                            if (DataStore.connectionTestURL.startsWith("https://")) {
                                R.string.connection_test_available
                            } else {
                                R.string.connection_test_available_http
                            }, elapsed
                        )
                    )
                }

            } catch (e: Exception) {
                Logs.w(e.toString())
                val shouldRetry = onMainDispatcher {
                    if (generation != stateGeneration) {
                        isEnabled = true
                        false
                    } else if (!DataStore.serviceState.connected) {
                        isEnabled = true
                        changeState(DataStore.serviceState)
                        false
                    } else if (e.message == app.getString(R.string.connection_test_timeout)) {
                        setStatus(app.getString(R.string.connection_test_retrying))
                        Logs.i("connection test timed out; retrying once")
                        true
                    } else {
                        showConnectionTestFailure(activity, generation, e)
                        false
                    }
                }
                if (!shouldRetry) return@runOnDefaultDispatcher
                try {
                    activity.urlTest()
                    val totalElapsed = SystemClock.elapsedRealtime() - startedAt
                    onMainDispatcher {
                        isEnabled = true
                        if (generation != stateGeneration) return@onMainDispatcher
                        if (!DataStore.serviceState.connected) {
                            changeState(DataStore.serviceState)
                            return@onMainDispatcher
                        }
                        setStatus(
                            app.getString(
                                R.string.connection_test_available_after_retry,
                                totalElapsed
                            )
                        )
                    }
                } catch (retryError: Exception) {
                    Logs.w(retryError.toString())
                    onMainDispatcher {
                        showConnectionTestFailure(activity, generation, retryError)
                    }
                }
            }
        }
    }

    private fun showConnectionTestFailure(activity: MainActivity, generation: Int, e: Exception) {
        isEnabled = true
        // Do not report "context canceled", "use of closed network connection"
        // etc. after the user stopped or switched the node.
        if (generation != stateGeneration) return
        if (!DataStore.serviceState.connected) {
            changeState(DataStore.serviceState)
            return
        }
        // The box may have been closed while the test was running ("dns router
        // closed"). Restore the state that is actually current.
        setStatus(app.getText(R.string.vpn_connected))
        val failure = io.nekohasekai.sagernet.group.classifyUpdateFailure(e)
        activity.snackbar(
            if (failure.kind == io.nekohasekai.sagernet.group.UpdateFailureKind.NETWORK_INTERFACE) {
                failure.localizedMessage()
            } else {
                app.getString(R.string.connection_test_error, e.readableMessage)
            }
        ).show()
    }

}
