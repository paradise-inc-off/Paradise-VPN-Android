package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.components.ParadiseLogoMark
import su.paradisevpn.android.ui.motion.ParadiseMotion

private data class OnboardingPage(
    val icon: ImageVector,
    val eyebrowRu: String,
    val eyebrowEn: String,
    val titleRu: String,
    val titleEn: String,
    val bodyRu: String,
    val bodyEn: String,
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = remember {
        listOf(
            OnboardingPage(
                icon = AppIcons.Public,
                eyebrowRu = "Paradise VPN",
                eyebrowEn = "Paradise VPN",
                titleRu = "Свободный интернет\nв один тап",
                titleEn = "Open internet\nin one tap",
                bodyRu = "Выбирайте локацию вручную или оставьте Auto — Paradise сам подберёт лучший маршрут.",
                bodyEn = "Pick a location yourself or leave Auto enabled — Paradise will choose the best route for you.",
            ),
            OnboardingPage(
                icon = AppIcons.AutoAwesome,
                eyebrowRu = "Auto",
                eyebrowEn = "Auto",
                titleRu = "Работает даже когда\nобычные маршруты недоступны",
                titleEn = "Keeps working when\nnormal routes are unavailable",
                bodyRu = "Auto проверяет доступные серверы и при необходимости переключается на маршрут обхода ограничений.",
                bodyEn = "Auto checks available servers and can fall back to the restriction-bypass route when needed.",
            ),
            OnboardingPage(
                icon = AppIcons.RocketLaunch,
                eyebrowRu = "Пробный период",
                eyebrowEn = "Trial",
                titleRu = "Попробуйте Paradise\nперед покупкой",
                titleEn = "Try Paradise\nbefore you buy",
                bodyRu = "После входа мы проверим доступность пробного периода в вашем аккаунте и предложим активировать его прямо в приложении.",
                bodyEn = "After sign-in we'll check whether your account is eligible for a trial and offer activation right in the app.",
            ),
        )
    }
    var page by remember { mutableIntStateOf(0) }
    val item = pages[page]

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        val landscapeLayout = maxWidth >= 700.dp && maxWidth > maxHeight

        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ParadiseLogoMark(
                    modifier = Modifier.size(42.dp),
                    contentDescription = "Paradise VPN",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (page < pages.lastIndex) {
                        TextButton(onClick = onComplete) {
                            Text(tr("Пропустить", "Skip"))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pages.indices.forEach { index ->
                            Box(
                                modifier = Modifier
                                    .size(width = if (index == page) 26.dp else 8.dp, height = 8.dp)
                                    .background(
                                        if (index == page) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        shape = ParadiseShape,
                                    ),
                            )
                        }
                    }
                }
            }

            if (landscapeLayout) {
                Spacer(Modifier.height(14.dp))
                AnimatedContent(
                    targetState = item,
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        fadeIn(ParadiseMotion.enterSpec()) togetherWith fadeOut(ParadiseMotion.exitSpec())
                    },
                    label = "onboardingLandscape",
                ) { current ->
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(40.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(0.8f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Card(
                                shape = ParadiseShape,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            ) {
                                Icon(
                                    imageVector = current.icon,
                                    contentDescription = null,
                                    modifier = Modifier.padding(30.dp).size(58.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Spacer(Modifier.height(18.dp))
                        Text(
                                tr(current.eyebrowRu, current.eyebrowEn),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1.2f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                tr(current.titleRu, current.titleEn),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                tr(current.bodyRu, current.bodyEn),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(22.dp))
                            Button(
                                onClick = { if (page < pages.lastIndex) page += 1 else onComplete() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                shape = ParadiseShape,
                            ) {
                                Text(
                                    if (page < pages.lastIndex) tr("Далее", "Continue") else tr("Начать", "Get started"),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = item,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally),
                    transitionSpec = {
                        fadeIn(ParadiseMotion.enterSpec()) togetherWith fadeOut(ParadiseMotion.exitSpec())
                    },
                    label = "onboarding",
                ) { current ->
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Card(
                            shape = ParadiseShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                imageVector = current.icon,
                                contentDescription = null,
                                modifier = Modifier.padding(30.dp).size(58.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.height(28.dp))
                        Text(
                            tr(current.eyebrowRu, current.eyebrowEn),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tr(current.titleRu, current.titleEn),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            tr(current.bodyRu, current.bodyEn),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Button(
                    onClick = { if (page < pages.lastIndex) page += 1 else onComplete() },
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .align(Alignment.CenterHorizontally),
                    shape = ParadiseShape,
                ) {
                    Text(
                        if (page < pages.lastIndex) tr("Далее", "Continue") else tr("Начать", "Get started"),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
