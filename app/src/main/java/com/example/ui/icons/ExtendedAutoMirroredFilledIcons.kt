package androidx.compose.material.icons.automirrored.filled

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

val Icons.AutoMirrored.Filled.ArrowForwardIos: ImageVector
    get() {
        if (_arrowForwardIosAutomirroredFilled != null) {
            return _arrowForwardIosAutomirroredFilled!!
        }
        _arrowForwardIosAutomirroredFilled = materialIcon(name = "AutoMirrored.Filled.ArrowForwardIos", autoMirror = true) {
            materialPath {
                moveTo(6.23f, 20.23f)
                lineToRelative(1.77f, 1.77f)
                lineToRelative(10.0f, -10.0f)
                lineToRelative(-10.0f, -10.0f)
                lineToRelative(-1.77f, 1.77f)
                lineToRelative(8.23f, 8.23f)
                close()
            }
        }
        return _arrowForwardIosAutomirroredFilled!!
    }

private var _arrowForwardIosAutomirroredFilled: ImageVector? = null
