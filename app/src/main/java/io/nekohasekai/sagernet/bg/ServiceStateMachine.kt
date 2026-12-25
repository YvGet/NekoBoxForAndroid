package io.nekohasekai.sagernet.bg

/**
 * Pure transition rules for [BaseService], extracted so the decision table can
 * be unit tested without Android.
 *
 * The service is a single runner: start is only accepted while stopped, a stop
 * is ignored while an earlier stop is still tearing down, and a reload either
 * re-selects a profile (selector-only group), starts, stops, or is rejected
 * with a log line. Keeping these rules in one place makes the guards explicit
 * at the call sites.
 */
internal object ServiceStateMachine {

    enum class ReloadAction {
        /** Re-apply the selected profile inside the running box (selector group). */
        SelectProfile,
        Start,
        Stop,
        /** Nothing safe to do; the caller logs the illegal state. */
        Reject,
    }

    /** onStartCommand() only starts a runner from Stopped; anything else is ignored. */
    fun canAcceptStart(state: BaseService.State): Boolean = state == BaseService.State.Stopped

    fun reloadAction(state: BaseService.State, selectorOnly: Boolean): ReloadAction = when {
        selectorOnly -> ReloadAction.SelectProfile
        state == BaseService.State.Stopped -> ReloadAction.Start
        state.canStop -> ReloadAction.Stop
        else -> ReloadAction.Reject
    }

    /** changeState() only notifies listeners when the state changes or a message is attached. */
    fun shouldNotify(current: BaseService.State, next: BaseService.State, msg: String?): Boolean =
        current != next || msg != null

    /** stopRunner() ignores a second stop while the first one is still tearing down. */
    fun shouldStop(state: BaseService.State): Boolean = state != BaseService.State.Stopping
}
