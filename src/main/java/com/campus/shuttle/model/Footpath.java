package com.campus.shuttle.model;

/**
 * A fixed-duration walking connection between two distinct stops. Footpaths can
 * be used starting at any time of day (no schedule), and carry no transfer
 * buffer of their own -- the walk itself is the only cost.
 */
public record Footpath(String fromStopId, String toStopId, long walkSec) {
}
