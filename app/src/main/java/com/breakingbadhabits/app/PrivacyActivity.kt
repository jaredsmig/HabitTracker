package com.breakingbadhabits.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhTheme

/** The privacy rationale Health Connect requires before it will show its permission dialog. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BbhTheme {
                Column(
                    Modifier.fillMaxSize().background(Bbh.Background).systemBarsPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("How Breaking Bad Habits uses your health data", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "It reads your steps, food (including what Cronometer logs), weight and workouts from " +
                            "Health Connect, so habits like \"Weigh myself\" and \"Track meal\" can tick themselves off " +
                            "and the Vitals tab can show your day.\n\n" +
                            "It only reads. Nothing is written to Health Connect, and nothing leaves your phone — " +
                            "the data is stored in the app's own database on this device."
                    )
                    Button(onClick = { finish() }) { Text("Got it") }
                }
            }
        }
    }
}
