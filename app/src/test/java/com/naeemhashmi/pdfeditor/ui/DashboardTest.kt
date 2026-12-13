package com.naeemhashmi.pdfeditor.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DashboardTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlyAdminsHaveSixDestinations() {
        assertEquals(5, Routes.destinations(false).size)
        assertFalse(Routes.DASHBOARD in Routes.destinations(false))
        assertEquals(6, Routes.destinations(true).size)
        assertEquals(Routes.DASHBOARD, Routes.destinations(true).last())
    }

    @Test
    fun protectedAccountHasNoSuspendButton() {
        val row =
            JSONObject(
                """{"label":"owner@example.com","flagged":false,"books":2,"reviews":1,"protected":true}"""
            )
        compose.setContent { ModerationRow(DashboardSection.Users, row, {}, {}) }
        compose.onNodeWithText("Active").assertExists()
        compose.onNodeWithContentDescription("More actions for owner@example.com").performClick()
        compose.onNodeWithText("View details").assertHasClickAction()
        compose.onNodeWithText("Suspend user").assertDoesNotExist()
    }

    @Test
    fun reportsLinkToBookAndResolution() {
        val row =
            JSONObject(
                """{"label":"Example book","book":"id","kind":"copyright","created":"2026-12-13","detail":"Rights issue","flagged":false}"""
            )
        var action = false
        var book = false
        compose.setContent {
            ModerationRow(DashboardSection.Reports, row, { action = true }, { book = true })
        }
        compose.onNodeWithContentDescription("More actions for Example book").performClick()
        compose.onNodeWithText("Manage book").performClick()
        compose.onNodeWithContentDescription("More actions for Example book").performClick()
        compose.onNodeWithText("Resolve").performClick()
        compose.runOnIdle { assertTrue(action && book) }
    }

    @Test
    fun hiddenReviewsCanBeRestored() {
        val row =
            JSONObject(
                """{"label":"Example book","quality":3,"authenticity":5,"reviewer":"reader@example.com","flagged":true}"""
            )
        compose.setContent { ModerationRow(DashboardSection.Reviews, row, {}, {}) }
        compose.onNodeWithContentDescription("More actions for Example book").performClick()
        compose.onNodeWithText("Restore review").assertHasClickAction()
        compose.onNodeWithText("Hide review").assertDoesNotExist()
    }
}
