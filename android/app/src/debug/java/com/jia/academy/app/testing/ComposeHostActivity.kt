package com.jia.academy.app.testing

import androidx.activity.ComponentActivity

/**
 * Explicit host for isolated Compose instrumentation tests.
 *
 * Keeping this activity in the debug variant avoids relying on an implicit
 * activity supplied by the Compose test manifest when the app manifest is merged.
 */
class ComposeHostActivity : ComponentActivity()
