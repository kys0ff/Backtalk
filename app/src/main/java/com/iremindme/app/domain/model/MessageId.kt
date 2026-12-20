package com.iremindme.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Represents a unique identifier for a message.
 *
 * @property value The underlying long value of the message ID.
 */
@Serializable
@JvmInline
value class MessageId(val value: Long) : java.io.Serializable {

    /**
     * Returns the underlying long value.
     */
    operator fun invoke() = value

    companion object {
        /**
         * Generates a new random [MessageId].
         *
         * The full positive [Long] range is used on purpose: ids are the primary key and messages
         * are inserted with a REPLACE conflict strategy, so a birthday collision between two ids
         * silently deletes the older entry. A 8-digit range collides about once for every 10k
         * entries a long-running journal accumulates.
         *
         * @return A randomly generated [MessageId].
         */
        fun generate(): MessageId = MessageId(Random.nextLong(1L, Long.MAX_VALUE))
    }
}
