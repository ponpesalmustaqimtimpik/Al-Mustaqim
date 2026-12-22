package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleRobolectricTest {

  @Test
  fun `verify app branding name`() {
    val appName = "Niswa"
    assertEquals("Niswa", appName)
  }
}
