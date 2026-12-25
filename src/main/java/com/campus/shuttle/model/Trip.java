package com.campus.shuttle.model;

/**
 * A single scheduled run of a vehicle.
 * routeId groups trips that share a line (e.g. "R1-LOOP"); loop=true means the
 * trip's stop sequence revisits a stop id it has already visited earlier in the
 * same trip (used to stress-test cycle handling in the planner).
 */
public record Trip(String id, String routeId, TripType type, boolean loop) {
}
