package io.nekohasekai.sagernet.ui

internal enum class ProfileListEmptyState {
    HIDDEN,
    EMPTY_GROUP,
    EMPTY_SUBSCRIPTION,
}

internal fun profileListEmptyState(
    hasLoaded: Boolean,
    filterQuery: String,
    itemCount: Int,
    isSubscription: Boolean,
): ProfileListEmptyState {
    if (!hasLoaded || filterQuery.isNotEmpty() || itemCount > 0) {
        return ProfileListEmptyState.HIDDEN
    }
    return if (isSubscription) {
        ProfileListEmptyState.EMPTY_SUBSCRIPTION
    } else {
        ProfileListEmptyState.EMPTY_GROUP
    }
}

internal fun shouldHideEmptyUngroupedGroup(groupCount: Int, profileCount: Long): Boolean =
    groupCount > 1 && profileCount == 0L
