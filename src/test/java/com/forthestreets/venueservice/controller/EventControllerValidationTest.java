package com.forthestreets.venueservice.controller;

import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.service.EventService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = EventController.class)
@DisplayName("🎯 Event HTTP Request Validation Tests")
@ActiveProfiles("test")
class EventControllerValidationTest {

    private static final String EVENTS_API_PATH = "/api/v1/venues/7/events";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EventService eventService;

    private static String happyHourJson(String title, String start, String end) {
        return """
                {
                  "type": "HAPPY_HOUR",
                  "title": "%s",
                  "description": "$2 off all local craft draft beers",
                  "localStartTime": "%s",
                  "localEndTime": "%s",
                  "drinkSpecials": "$3 Draft Beers",
                  "foodSpecials": "$5 Cheeseburgers"
                }
                """.formatted(title, start, end);
    }

    @Nested
    @DisplayName("Polymorphic Payload Binding")
    class PayloadBindingTests {

        @Test
        @DisplayName("Success: A valid happy hour is created with a Location header")
        void shouldCreateHappyHour() throws Exception {
            SpecialResponse created = new SpecialResponse(
                    31L, HappyHour.TYPE, "Market Street After-Work Specials",
                    "$2 off all local craft draft beers",
                    Instant.parse("2026-09-04T23:00:00Z"), Instant.parse("2026-09-05T03:00:00Z"),
                    "4:00 PM", "8:00 PM",
                    "$3 Draft Beers", "$5 Cheeseburgers", null, true);

            when(eventService.addEvent(anyLong(), any())).thenReturn(created);

            mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(happyHourJson("Market Street After-Work Specials",
                                    "2026-09-04T16:00:00", "2026-09-04T20:00:00")))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.endsWith("/api/v1/venues/7/events/31")))
                    .andExpect(jsonPath("$.type").value(HappyHour.TYPE))
                    .andExpect(jsonPath("$.localStartTime").value("4:00 PM"));

            verify(eventService).addEvent(anyLong(), any());
        }

        @Test
        @DisplayName("Failure: An unrecognised 'type' is a client error, not a 500")
        void shouldRejectUnknownEventType() throws Exception {
            String unknownType = """
                    {
                      "type": "KARAOKE_NIGHT",
                      "title": "Karaoke",
                      "localStartTime": "2026-09-04T16:00:00",
                      "localEndTime": "2026-09-04T20:00:00"
                    }
                    """;

            mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(unknownType))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(eventService);
        }

        @Test
        @DisplayName("Failure: A payload with no 'type' cannot be bound to a subtype")
        void shouldRejectMissingEventType() throws Exception {
            String noType = """
                    {
                      "title": "Untyped",
                      "localStartTime": "2026-09-04T16:00:00",
                      "localEndTime": "2026-09-04T20:00:00"
                    }
                    """;

            mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(noType))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(eventService);
        }
    }

    @Nested
    @DisplayName("Window & Field Constraints")
    class ConstraintTests {

        @Test
        @DisplayName("Validation Failure: An end time before the start time is rejected at the edge")
        void shouldRejectInvertedWindow() throws Exception {
            MvcResult result = mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(happyHourJson("Backwards Happy Hour",
                                    "2026-09-04T20:00:00", "2026-09-04T16:00:00")))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            Map<String, Object> body = objectMapper.readValue(
                    result.getResponse().getContentAsString(), new TypeReference<>() {});

            @SuppressWarnings("unchecked")
            Map<String, String> errors = (Map<String, String>) body.get("errors");

            // This is the ck_events_window constraint, caught before it reaches Postgres.
            assertThat(errors).isNotNull();
            assertThat(errors.values()).contains("End time must be after start time");

            verifyNoInteractions(eventService);
        }

        @Test
        @DisplayName("Validation Failure: A blank title is rejected")
        void shouldRejectBlankTitle() throws Exception {
            MvcResult result = mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(happyHourJson("   ",
                                    "2026-09-04T16:00:00", "2026-09-04T20:00:00")))
                    .andExpect(status().isBadRequest())
                    .andReturn();

            Map<String, Object> body = objectMapper.readValue(
                    result.getResponse().getContentAsString(), new TypeReference<>() {});

            @SuppressWarnings("unchecked")
            Map<String, String> errors = (Map<String, String>) body.get("errors");

            assertThat(errors).containsKey("title");
            verifyNoInteractions(eventService);
        }

        @Test
        @DisplayName("Validation Failure: A missing start time is rejected")
        void shouldRejectMissingStartTime() throws Exception {
            String noStart = """
                    {
                      "type": "SPECIAL",
                      "title": "Game Day IPA Pint Special",
                      "localEndTime": "2026-09-04T20:00:00"
                    }
                    """;

            mockMvc.perform(post(EVENTS_API_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(noStart))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(eventService);
        }
    }

    @Nested
    @DisplayName("Delete Tests")
    class DeleteTests {

        @Test
        @DisplayName("Success: A delete returns 204 with no body")
        void shouldReturnNoContentOnDelete() throws Exception {
            mockMvc.perform(delete(EVENTS_API_PATH + "/31"))
                    .andExpect(status().isNoContent());

            verify(eventService).deleteEvent(7L, 31L);
        }

        @Test
        @DisplayName("Failure: A non-numeric event id is a 400, not a 500")
        void shouldRejectNonNumericEventId() throws Exception {
            mockMvc.perform(delete(EVENTS_API_PATH + "/not-a-number"))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(eventService);
        }
    }
}
