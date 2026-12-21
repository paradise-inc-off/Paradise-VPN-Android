package su.paradisevpn.android.data

import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPolicyTest {
    @Test fun anyIdentityChangeInvalidatesFeed() {
        val binding = FeedBinding(10, 20, "https://a.example", "revision")
        assertTrue(binding.matches(10, 20, "https://a.example"))
        assertFalse(binding.matches(11, 20, "https://a.example"))
        assertFalse(binding.matches(10, 21, "https://a.example"))
        assertFalse(binding.matches(10, 20, "https://b.example"))
    }

    @Test fun staleFeedRequiresTemporaryErrorAndBoundedAge() {
        val maxAge = 48L * 3_600_000L
        assertTrue(canUseStaleFeed(SocketTimeoutException(), maxAge))
        assertTrue(canUseStaleFeed(TemporaryFeedFailure("503"), 100))
        assertFalse(canUseStaleFeed(SocketTimeoutException(), maxAge + 1))
        assertFalse(canUseStaleFeed(SocketTimeoutException(), -1))
        assertFalse(canUseStaleFeed(FeedAccessDenied("403"), 100))
        assertFalse(canUseStaleFeed(SubscriptionFeedException("invalid JSON"), 100))
        assertFalse(canUseStaleFeed(CancellationException(), 100))
        assertFalse(canUseStaleFeed(SSLHandshakeException("TLS"), 100))
    }
}
