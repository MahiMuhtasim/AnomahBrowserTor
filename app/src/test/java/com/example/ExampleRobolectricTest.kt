package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read anomah tor branding strings from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Anomah Tor", context.getString(R.string.app_name))
    assertEquals("Version MA002", context.getString(R.string.app_version_label))
    assertEquals("Build by Mahi Muhtasim", context.getString(R.string.creator_signature))
  }
}
