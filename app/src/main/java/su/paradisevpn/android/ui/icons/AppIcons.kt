package su.paradisevpn.android.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.phosphor.icons.PhIcons
import com.phosphor.icons.filled.CrownFill
import com.phosphor.icons.filled.DotsThreeFill
import com.phosphor.icons.filled.GlobeFill
import com.phosphor.icons.filled.HouseFill
import com.phosphor.icons.filled.WalletFill
import com.phosphor.icons.regular.ArrowClockwise
import com.phosphor.icons.regular.Bank
import com.phosphor.icons.regular.ArrowLeft
import com.phosphor.icons.regular.ArrowSquareOut
import com.phosphor.icons.regular.ArrowsClockwise
import com.phosphor.icons.regular.CaretDown
import com.phosphor.icons.regular.CaretRight
import com.phosphor.icons.regular.CellSignalFull
import com.phosphor.icons.regular.ChatCircle
import com.phosphor.icons.regular.Check
import com.phosphor.icons.regular.CheckCircle
import com.phosphor.icons.regular.CloudSlash
import com.phosphor.icons.regular.Copy
import com.phosphor.icons.regular.CreditCard
import com.phosphor.icons.regular.Crown
import com.phosphor.icons.regular.Devices
import com.phosphor.icons.regular.DotsThree
import com.phosphor.icons.regular.DownloadSimple
import com.phosphor.icons.regular.Envelope
import com.phosphor.icons.regular.Eye
import com.phosphor.icons.regular.EyeSlash
import com.phosphor.icons.regular.FileText
import com.phosphor.icons.regular.Gauge
import com.phosphor.icons.regular.Gift
import com.phosphor.icons.regular.Globe
import com.phosphor.icons.regular.Headset
import com.phosphor.icons.regular.Hourglass
import com.phosphor.icons.regular.House
import com.phosphor.icons.regular.Info
import com.phosphor.icons.regular.Lightning
import com.phosphor.icons.regular.Link
import com.phosphor.icons.regular.Lock
import com.phosphor.icons.regular.MagnifyingGlass
import com.phosphor.icons.regular.Minus
import com.phosphor.icons.regular.Money
import com.phosphor.icons.regular.Palette
import com.phosphor.icons.regular.PaperPlaneTilt
import com.phosphor.icons.regular.PencilSimple
import com.phosphor.icons.regular.Plus
import com.phosphor.icons.regular.Power
import com.phosphor.icons.regular.Pulse
import com.phosphor.icons.regular.PushPin
import com.phosphor.icons.regular.Rocket
import com.phosphor.icons.regular.ShareNetwork
import com.phosphor.icons.regular.Shield
import com.phosphor.icons.regular.ShieldCheck
import com.phosphor.icons.regular.SignOut
import com.phosphor.icons.regular.Sparkle
import com.phosphor.icons.regular.Star
import com.phosphor.icons.regular.Ticket
import com.phosphor.icons.regular.Translate
import com.phosphor.icons.regular.Trash
import com.phosphor.icons.regular.User
import com.phosphor.icons.regular.UsersThree
import com.phosphor.icons.regular.Wallet
import com.phosphor.icons.regular.WarningCircle
import com.phosphor.icons.regular.X

/**
 * Phosphor icons (https://phosphoricons.com/), regular weight.
 * Fill variants are only for the selected navigation item.
 */
object AppIcons {
    val Home: ImageVector get() = PhIcons.Regular.House
    val HomeSelected: ImageVector get() = PhIcons.Filled.HouseFill
    val Public: ImageVector get() = PhIcons.Regular.Globe
    val PublicSelected: ImageVector get() = PhIcons.Filled.GlobeFill
    val WorkspacePremium: ImageVector get() = PhIcons.Regular.Crown
    val WorkspacePremiumSelected: ImageVector get() = PhIcons.Filled.CrownFill
    val AccountBalanceWallet: ImageVector get() = PhIcons.Regular.Wallet
    val AccountBalanceWalletSelected: ImageVector get() = PhIcons.Filled.WalletFill
    val MoreHoriz: ImageVector get() = PhIcons.Regular.DotsThree
    val MoreHorizSelected: ImageVector get() = PhIcons.Filled.DotsThreeFill
    val Person: ImageVector get() = PhIcons.Regular.User
    val Email: ImageVector get() = PhIcons.Regular.Envelope
    val Lock: ImageVector get() = PhIcons.Regular.Lock
    val Visibility: ImageVector get() = PhIcons.Regular.Eye
    val VisibilityOff: ImageVector get() = PhIcons.Regular.EyeSlash
    val Send: ImageVector get() = PhIcons.Regular.PaperPlaneTilt
    val CheckCircle: ImageVector get() = PhIcons.Regular.CheckCircle
    val ErrorOutline: ImageVector get() = PhIcons.Regular.WarningCircle
    val KeyboardArrowRight: ImageVector get() = PhIcons.Regular.CaretRight
    val KeyboardArrowDown: ImageVector get() = PhIcons.Regular.CaretDown
    val Devices: ImageVector get() = PhIcons.Regular.Devices
    val Add: ImageVector get() = PhIcons.Regular.Plus
    val Remove: ImageVector get() = PhIcons.Regular.Minus
    val Link: ImageVector get() = PhIcons.Regular.Link
    val ContentCopy: ImageVector get() = PhIcons.Regular.Copy
    val Fragmentation: ImageVector by lazy {
        ImageVector.Builder("Fragmentation", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.5f, strokeLineJoin = StrokeJoin.Round) {
                // A single packet above its three fragments.
                moveTo(2.5f, 4f)
                horizontalLineTo(21.5f)
                verticalLineTo(10f)
                horizontalLineTo(2.5f)
                close()
                for (left in listOf(2.5f, 9.5f, 16.5f)) {
                    moveTo(left, 14f)
                    horizontalLineTo(left + 5f)
                    verticalLineTo(20f)
                    horizontalLineTo(left)
                    close()
                }
            }
        }.build()
    }
    val Speed: ImageVector get() = PhIcons.Regular.Gauge
    val Refresh: ImageVector get() = PhIcons.Regular.ArrowClockwise
    val Autorenew: ImageVector get() = PhIcons.Regular.ArrowsClockwise
    val Edit: ImageVector get() = PhIcons.Regular.PencilSimple
    val DeleteOutline: ImageVector get() = PhIcons.Regular.Trash
    val Delete: ImageVector get() = PhIcons.Regular.Trash
    val PowerSettingsNew: ImageVector get() = PhIcons.Regular.Power
    val HourglassTop: ImageVector get() = PhIcons.Regular.Hourglass
    val Bolt: ImageVector get() = PhIcons.Regular.Lightning
    val Security: ImageVector get() = PhIcons.Regular.Shield
    val Shield: ImageVector get() = PhIcons.Regular.Shield
    val VerifiedUser: ImageVector get() = PhIcons.Regular.ShieldCheck
    val AutoAwesome: ImageVector get() = PhIcons.Regular.Sparkle
    val PushPin: ImageVector get() = PhIcons.Regular.PushPin
    val Check: ImageVector get() = PhIcons.Regular.Check
    val CloudOff: ImageVector get() = PhIcons.Regular.CloudSlash
    val NetworkCheck: ImageVector get() = PhIcons.Regular.CellSignalFull
    val RocketLaunch: ImageVector get() = PhIcons.Regular.Rocket
    val SupervisorAccount: ImageVector get() = PhIcons.Regular.UsersThree
    val CardGiftcard: ImageVector get() = PhIcons.Regular.Gift
    val Redeem: ImageVector get() = PhIcons.Regular.Gift
    val Language: ImageVector get() = PhIcons.Regular.Translate
    val Sync: ImageVector get() = PhIcons.Regular.ArrowsClockwise
    val ColorLens: ImageVector get() = PhIcons.Regular.Palette
    val SystemUpdate: ImageVector get() = PhIcons.Regular.DownloadSimple
    val SupportAgent: ImageVector get() = PhIcons.Regular.Headset
    val Logout: ImageVector get() = PhIcons.Regular.SignOut
    val ChatBubbleOutline: ImageVector get() = PhIcons.Regular.ChatCircle
    val Info: ImageVector get() = PhIcons.Regular.Info
    val Description: ImageVector get() = PhIcons.Regular.FileText
    val Search: ImageVector get() = PhIcons.Regular.MagnifyingGlass
    val Clear: ImageVector get() = PhIcons.Regular.X
    val Share: ImageVector get() = PhIcons.Regular.ShareNetwork
    val Stars: ImageVector get() = PhIcons.Regular.Star
    val CreditCard: ImageVector get() = PhIcons.Regular.CreditCard
    val Bank: ImageVector get() = PhIcons.Regular.Bank
    val Payments: ImageVector get() = PhIcons.Regular.Money
    val Download: ImageVector get() = PhIcons.Regular.DownloadSimple
    val OpenInBrowser: ImageVector get() = PhIcons.Regular.ArrowSquareOut
    val Close: ImageVector get() = PhIcons.Regular.X
    val ArrowBack: ImageVector get() = PhIcons.Regular.ArrowLeft
    val ConfirmationNumber: ImageVector get() = PhIcons.Regular.Ticket
    val Pulse: ImageVector get() = PhIcons.Regular.Pulse
}
