package com.campus.shuttle.model;

/**
 * One scheduled visit of a trip to a stop.
 * arrivalSec/departureSec are seconds since the start of the service day and
 * may legitimately exceed 86 400 (24:00:00) for trips that run past midnight;
 * see docs/architecture.md for the service-day convention.
 */
public record StopTime(String tripId, int sequence, String stopId, long arrivalSec, long departureSec) {
}
