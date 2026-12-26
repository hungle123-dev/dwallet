package com.dwallet.common.event.inbox;

import com.dwallet.common.event.EventEnvelope;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@Component
public class EventReader {

    private final ObjectReader reader;

    public EventReader(JsonMapper jsonMapper) {
        //bên gửi thêm trường mới thì bên nhận cũ vẫn đọc được
        this.reader = jsonMapper.readerFor(new TypeReference<EventEnvelope<JsonNode>>() {
        }).without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    public EventEnvelope<JsonNode> read(String message) {
        try {
            EventEnvelope<JsonNode> event = reader.readValue(message);
            if (event.eventId() == null || event.eventType() == null || event.payload() == null) {
                throw new InvalidEventException("Event is missing eventId, eventType or payload");
            }
            return event;
        } catch (JacksonException e) {
            throw new InvalidEventException("Message is not an event", e);
        }
    }

}
