package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileListStateTest {

    @Test
    fun hidesEmptyStateBeforeProfilesAreLoaded() {
        assertEquals(
            ProfileListEmptyState.HIDDEN,
            profileListEmptyState(
                hasLoaded = false,
                filterQuery = "",
                itemCount = 0,
                isSubscription = false,
            ),
        )
    }

    @Test
    fun hidesEmptyStateWhenProfilesExist() {
        assertEquals(
            ProfileListEmptyState.HIDDEN,
            profileListEmptyState(
                hasLoaded = true,
                filterQuery = "",
                itemCount = 2,
                isSubscription = false,
            ),
        )
    }

    @Test
    fun hidesEmptyStateWhileSearchHasNoResults() {
        assertEquals(
            ProfileListEmptyState.HIDDEN,
            profileListEmptyState(
                hasLoaded = true,
                filterQuery = "missing",
                itemCount = 0,
                isSubscription = false,
            ),
        )
    }

    @Test
    fun offersImportActionsForAnEmptyGroup() {
        assertEquals(
            ProfileListEmptyState.EMPTY_GROUP,
            profileListEmptyState(
                hasLoaded = true,
                filterQuery = "",
                itemCount = 0,
                isSubscription = false,
            ),
        )
    }

    @Test
    fun offersSubscriptionUpdateForAnEmptySubscription() {
        assertEquals(
            ProfileListEmptyState.EMPTY_SUBSCRIPTION,
            profileListEmptyState(
                hasLoaded = true,
                filterQuery = "",
                itemCount = 0,
                isSubscription = true,
            ),
        )
    }

    @Test
    fun keepsTheOnlyEmptyDefaultGroupSoOnboardingCanShow() {
        assertEquals(false, shouldHideEmptyUngroupedGroup(groupCount = 1, profileCount = 0))
    }

    @Test
    fun hidesAnEmptyDefaultGroupWhenOtherGroupsExist() {
        assertEquals(true, shouldHideEmptyUngroupedGroup(groupCount = 2, profileCount = 0))
    }

    @Test
    fun keepsTheDefaultGroupWhenItContainsProfiles() {
        assertEquals(false, shouldHideEmptyUngroupedGroup(groupCount = 2, profileCount = 3))
    }
}
