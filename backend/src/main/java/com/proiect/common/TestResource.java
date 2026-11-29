package com.proiect.common;

import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/test")
@PermitAll
public class TestResource {

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String getTestMessage() {
        return "test - conexiunea dintre Vue și Quarkus funcționează! -Ioana";
    }
}
