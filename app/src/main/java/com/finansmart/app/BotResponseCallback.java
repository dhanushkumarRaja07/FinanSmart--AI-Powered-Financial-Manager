package com.finansmart.app;

public interface BotResponseCallback {
    void onResponse(String response);
    void onError(Throwable t);
}
