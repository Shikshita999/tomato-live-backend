package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public class EvalActorsDto {

    public record ActorInput(
            String id,
            String name,
            @JsonAlias({"lat"}) Double latitude,
            @JsonAlias({"lon", "lng"}) Double longitude,
            @JsonProperty("capacity") @JsonAlias({"rider_capacity"}) Integer capacity,
            @JsonProperty("avg_prep_minutes") Integer avgPrepMinutes,
            String username,
            String password
    ) {}

    public record EvalActorsRequest(
            List<ActorInput> customers,
            List<ActorInput> restaurants,
            List<ActorInput> riders,
            @JsonProperty("rider_capacity") @JsonAlias({"riderCapacity"}) Integer riderCapacity
    ) {}

    public record CreatedActor(
            String id,
            String role,
            String username,
            String token
    ) {}

    public record EvalActorsResponse(
            List<CreatedActor> customers,
            List<CreatedActor> restaurants,
            List<CreatedActor> riders,
            Map<String, String> tokens
    ) {}
}
