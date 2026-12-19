// NEBOKRAI: replacement for the removed PetLib module (needs Rust cross-compilation; pets are not wanted).
package org.nebokrai.launcher

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ArmModel { Classic, Slim }
enum class PetAnimation { Idle, Walking }
enum class PetTapReaction { Squash, Interact }

/** No-op: the 3D player preview is not part of Nebokrai. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PetModelView(
    modifier: Modifier = Modifier,
    skin: ByteArray? = null,
    cape: ByteArray? = null,
    arm: ArmModel? = null,
    yaw: Float = 0f,
    lightAzimuth: Float = 0f,
    animation: PetAnimation? = PetAnimation.Idle,
    animationSpeed: Float = 1f,
    tapReaction: PetTapReaction = PetTapReaction.Squash,
    dragYaw: Boolean = true,
    gazeEnabled: Boolean = true,
    safeArea: Dp = 8.dp,
) {
}
