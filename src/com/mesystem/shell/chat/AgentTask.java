package com.mesystem.shell;

import java.util.concurrent.atomic.AtomicInteger;

final class AgentTask {
    private static final AtomicInteger ids=new AtomicInteger(100);
    final int notificationId=ids.incrementAndGet();
    final long started=System.currentTimeMillis(),thread;
    final OpenAiClient.Cancel token;
    final ChatStore.Message answer;
    final AgentConfig config;
    volatile String title,phase=Language.text(R.string.responding),state=Language.text(R.string.running),actualModel="";
    final java.util.Map<Long,ChatStore.Message> children=new java.util.LinkedHashMap<>();
    AgentTask parent;
    volatile int teamLimit;
    boolean drain,voice;
    // IDs exist in the durable outbox until committed to the answer by its worker.
    final java.util.LinkedHashMap<Long,String> directions=new java.util.LinkedHashMap<>();
    volatile boolean redirect;
    volatile Runnable interruptSample;
    volatile TurnTools.Question question;
    String reply;
    boolean acceptsDirection() { return answer.id>0 && !token.stopped && "streaming".equals(answer.state); }
    int sampleStart; // start of the last response, read only after task settlement
    volatile long step;
    volatile int totalTokens,lastInputTokens,contextEstimate;
    AgentTask(ChatStore.Message answer,AgentConfig config,OpenAiClient.Cancel token,String title) {
        this.answer=answer; this.thread=answer.thread; this.config=config; this.token=token; this.title=title;
    }
    String label() { return config.name+" · "+title; }
}
