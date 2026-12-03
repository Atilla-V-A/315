package com.example.demo.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaKeepAliveTest {

    @Test
    @SuppressWarnings("unchecked")
    void pingSendsToTheKeepAliveTopicOnly() {
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
        CompletableFuture<SendResult<Object, Object>> sent = new CompletableFuture<>();
        when(template.send(any(String.class), any(), any())).thenReturn(sent);

        new KafkaKeepAlive(template).ping();

        verify(template).send(eq(KafkaTopicConfig.KEEP_ALIVE), eq(KafkaKeepAlive.KEY), any(Map.class));
    }
}
