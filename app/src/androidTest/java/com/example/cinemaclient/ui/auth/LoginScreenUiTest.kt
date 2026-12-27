package com.example.cinemaclient.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginScreenUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<LoginActivity>()

    @Test
    fun testLoginFieldsAndButtonsVisible() {
        compose.onNodeWithText("Вход в Кинотеатр").assertIsDisplayed()
        field("Email").assertIsDisplayed()
        field("Пароль").assertIsDisplayed()
        compose.onNodeWithText("Войти").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Нет аккаунта? Зарегистрироваться").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun testTypingCredentialsIntoFields() {
        val email = "viewer@example.test"
        val password = "example-password"

        field("Email").performTextInput(email)
        field("Пароль").performScrollTo().performTextInput(password)
        closeSoftKeyboard()
        compose.onNodeWithContentDescription("Показать пароль").performScrollTo().performClick()

        field("Email").assertTextContains(email)
        field("Пароль").assertTextContains(password)
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
}
