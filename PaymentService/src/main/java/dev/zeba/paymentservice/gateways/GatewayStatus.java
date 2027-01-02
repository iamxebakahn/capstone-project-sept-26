package dev.zeba.paymentservice.gateways;

// What a gateway says about a payment link, in our own four words. Every gateway is translated into these.
public enum GatewayStatus {
    OPEN, PAID, EXPIRED, CANCELLED
}

/*
Our word	Meaning	                                        Razorpay's words that become it
OPEN	    Still waiting; nothing to change yet	        created, partially_paid
PAID	    The money arrived	                            paid
EXPIRED	    The time ran out, unpaid	                    expired
CANCELLED	Someone cancelled the link	                    cancelled
 */