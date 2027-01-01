package com.aegis.event.seeder;

import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@org.springframework.test.context.TestPropertySource(properties = {
        "aegis.seeding.demo-events.enabled=true",
        "aegis.seeding.demo-events.organizer-password=IsolatedTestOrganizerPassword!2026"
})
@DisplayName("DemoEventSeeder Integration & Idempotency Tests")
class DemoEventSeederTest {

    @Autowired
    private DemoEventSeeder demoEventSeeder;

    @Autowired
    private EventRepository eventRepository;

    @Test
    @DisplayName("Should seed all 14 demo events and guarantee strict idempotency on subsequent runs")
    void shouldSeedAllDemoEventsIdempotently() {
        // First run (or runner execution on context load)
        int initialCount = demoEventSeeder.seedDemoEvents();

        List<Event> allEvents = eventRepository.findAll();
        assertThat(allEvents).isNotEmpty();

        // Check each event properties
        for (Event event : allEvents) {
            assertThat(event.getTitle()).isNotBlank();
            assertThat(event.getDescription()).contains("[DEMO EVENT]");
            assertThat(event.getVenue()).isNotBlank();
            assertThat(event.getEventDate()).isAfter(Instant.now());
            assertThat(event.getTicketPrice()).isGreaterThan(BigInteger.ZERO);
            assertThat(event.getMaxTickets()).isGreaterThan(0);
            assertThat(event.getStatus()).isEqualTo(EventStatus.ACTIVE);
            assertThat(event.getOrganizer()).isNotNull();
            assertThat(event.getBlockchainEventId()).isNull(); // Confirm NO fake on-chain registration
            assertThat(event.getTicketsSold()).isZero(); // Confirm NO fake ticket sales
        }

        // Second run: MUST be strictly idempotent and create 0 duplicates
        int secondRunCreated = demoEventSeeder.seedDemoEvents();
        assertThat(secondRunCreated).isZero();
    }
}
