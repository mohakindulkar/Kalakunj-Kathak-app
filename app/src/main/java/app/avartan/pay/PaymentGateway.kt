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
 * Card, netbanking and wallet payments go through a payment company. This is the only thing the
 * rest of the app knows about one, so connecting Razorpay means writing one class and returning it
 * from [Gateways.forInstitute].
 *
 * What a real one needs, in order:
 *  1. A Razorpay account in the teacher's name, linked to the bank account fees should land in.
 *  2. A small server function that creates the order with the secret key. The secret must never be
 *     in the app: anyone can unpack an APK.
 *  3. `com.razorpay:checkout`, opened from [pay] with the order id and the public key id.
 *  4. The same server checking the payment's signature (or its webhook) before a fee is marked
 *     paid. Only then can a payment skip the teacher's confirmation.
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
