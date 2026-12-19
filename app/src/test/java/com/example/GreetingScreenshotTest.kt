package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.data.model.VehicleRecord
import com.example.ui.components.VehicleCard
import com.example.ui.theme.DNHATheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun vehicleCard_screenshot() {
    val sampleRecord = VehicleRecord(
        id = 1,
        pageNumber = 1,
        rawVehicleNumber = "5866",
        normalizedVehicles = "5866",
        teamMemberNumber = "345",
        teamMemberName = "Sunil Singh Panwar",
        mobileNumber = "9810446529",
        department = "BPD"
    )

    composeTestRule.setContent {
      DNHATheme {
        VehicleCard(
            record = sampleRecord,
            showAllDetails = true,
            isAdmin = true
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/vehicle_card.png")
  }
}

