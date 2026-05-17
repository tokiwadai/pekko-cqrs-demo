package com.example

/**
 * Marker trait for all types that must be serialized via Jackson CBOR.
 *
 * Every Command, Event, and State that crosses the persistence boundary
 * (i.e. is written to the journal or snapshot store) must extend this.
 *
 * Registered in application.conf:
 *   pekko.actor.serialization-bindings {
 *     "com.example.CborSerializable" = jackson-cbor
 *   }
 */
trait CborSerializable
