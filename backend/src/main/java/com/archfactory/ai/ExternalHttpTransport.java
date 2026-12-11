package com.archfactory.ai;

public interface ExternalHttpTransport {

    String post(String url, String bearerToken, String jsonBody);
}
