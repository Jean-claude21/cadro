package digital.kete.cadro.camera

import androidx.camera.compose.CameraXViewfinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the camera sees, filling its place. */
@Composable
fun CameraPicture(camera: PhoneCamera, modifier: Modifier = Modifier) {
    val request by camera.preview.collectAsStateWithLifecycle()
    request?.let { CameraXViewfinder(it, modifier) }
}
