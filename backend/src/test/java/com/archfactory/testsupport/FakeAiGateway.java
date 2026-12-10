package com.archfactory.testsupport;

import com.archfactory.ai.AiCall;
import com.archfactory.ai.AiGateway;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

public final class FakeAiGateway implements AiGateway {

    private final Queue<Object> script = new ArrayDeque<>();
    private final List<AiCall> calls = new ArrayList<>();

    public FakeAiGateway respond(String response) {
        script.add(response);
        return this;
    }

    @Override
    public String complete(AiCall call) {
        calls.add(call);
        if (script.isEmpty()) {
            throw new IllegalStateException("No scripted AI response");
        }
        Object next = script.remove();
        if (next instanceof RuntimeException ex) {
            throw ex;
        }
        return (String) next;
    }

    public List<AiCall> calls() {
        return List.copyOf(calls);
    }
}
