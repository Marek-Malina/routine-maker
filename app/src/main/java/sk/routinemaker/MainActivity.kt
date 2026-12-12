package sk.routinemaker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import sk.routinemaker.ui.navigation.NavGraph
import sk.routinemaker.ui.theme.RoutineMakerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoutineMakerTheme {
                NavGraph()
            }
        }
    }
}
