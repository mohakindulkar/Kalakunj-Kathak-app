package app.avartan.pay

import app.avartan.data.Institute
import kotlinx.coroutines.delay

data class Order(val studentId: String, val studentName: String, val amount: Int, val note: String)

sealed interface GatewayResult {
    data class Paid(val reference: String) : GatewayResult
    data class Failed(val reason: String) : GatewayResult
    data object Cancelled : GatewayResult
}

/**
 * The practice checkout: card, netbanking and wallet payments in the sample class, where no money
 * moves. Real online payments go through the server and the teacher's own Razorpay account, see
 * net/Online.kt and server/README.md. The secret key must never be in the app: anyone can unpack an APK.
 */
interface PaymentGateway {
    enum class Status { NotConnected, Test, Live }
    val status: Status
    suspend fun pay(order: Order, succeed: Boolean = true): GatewayResult
}

object Gateways {
    fun forInstitute(i: Institute?): PaymentGateway = if (i?.sample == true) TestGateway else NotConnected
}

private object NotConnected : PaymentGateway {
    override val status = PaymentGateway.Status.NotConnected
    override suspend fun pay(order: Order, succeed: Boolean) = GatewayResult.Failed("No payment gateway is connected yet.")
}

/** Walks through the whole checkout in the sample class. No money moves and no bank is contacted. */
private object TestGateway : PaymentGateway {
    override val status = PaymentGateway.Status.Test
    override suspend fun pay(order: Order, succeed: Boolean): GatewayResult {
        delay(1600)
        return if (succeed) GatewayResult.Paid("TEST-${order.studentId.hashCode().toUInt().toString(36).uppercase()}")
        else GatewayResult.Failed("Test failure")
    }
}
