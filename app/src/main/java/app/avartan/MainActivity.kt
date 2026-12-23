package app.avartan
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.LoadingIndicator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
class K : NavKey
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NavDisplay(backStack = listOf<NavKey>(K()), onBack = {}, entryProvider = entryProvider { entry<K> { LoadingIndicator() } }) }
    }
}
