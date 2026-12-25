package com.campus.shuttle.model;

/**
 * Minimum changeover time required at a stop when moving from one vehicle to a
 * different vehicle. Applies only stop-to-stop with stopId == stopId (an
 * in-place changeover); it never applies when staying on the same trip, and it
 * never applies to footpaths, which have no buffer of their own.
 */
public record Transfer(String stopId, long minTransferSec) {
}
