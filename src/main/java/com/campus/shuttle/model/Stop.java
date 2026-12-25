package com.campus.shuttle.model;

/** A physical stop on campus. lat/lon are approximate, for the map diagram only. */
public record Stop(String id, String name, double lat, double lon) {
}
