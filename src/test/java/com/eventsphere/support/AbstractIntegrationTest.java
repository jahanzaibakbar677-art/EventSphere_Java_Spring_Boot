package com.eventsphere.support;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.EventCategory;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.Venue;
import com.eventsphere.entity.enums.PublicationStatus;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.VerificationStatus;
import com.eventsphere.repository.EventCategoryRepository;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.OrganizerRepository;
import com.eventsphere.repository.RoleRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.repository.VenueRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base class for HTTP-level integration tests against a real PostgreSQL (Testcontainers) with the real
 * Flyway migrations. Each test creates its own uniquely named data, so tests are isolated without
 * truncating tables.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    public static final String PASSWORD = "Password123";

    /**
     * Singleton container shared by every integration test class (and by Spring's cached context).
     * Started once per JVM; Testcontainers' Ryuk sidecar removes it when the JVM exits.
     */
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected TransactionTemplate tx;
    @Autowired protected JwtService jwtService;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected UserRepository userRepository;
    @Autowired protected RoleRepository roleRepository;
    @Autowired protected OrganizerRepository organizerRepository;
    @Autowired protected VenueRepository venueRepository;
    @Autowired protected EventRepository eventRepository;
    @Autowired protected EventCategoryRepository eventCategoryRepository;
    @Autowired protected TicketCategoryRepository ticketCategoryRepository;

    // ------------------------------------------------------------------ actors

    protected record Actor(User user, String token) {
        public UUID id() {
            return user.getId();
        }

        public String bearer() {
            return "Bearer " + token;
        }
    }

    protected Actor newUser(RoleName... roles) {
        User user = tx.execute(s -> {
            User u = new User("u-" + UUID.randomUUID() + "@test.dev", passwordEncoder.encode(PASSWORD), "Test User", null);
            for (RoleName role : roles) {
                u.getRoles().add(roleRepository.findByName(role).orElseThrow());
            }
            return userRepository.save(u);
        });
        return new Actor(user, jwtService.generateAccessToken(AppUserPrincipal.from(user)).value());
    }

    protected Actor customer() {
        return newUser(RoleName.CUSTOMER);
    }

    protected Actor admin() {
        return newUser(RoleName.ADMIN);
    }

    protected record OrganizerActor(Actor actor, Organizer organizer) {
        public String bearer() {
            return actor.bearer();
        }
    }

    protected OrganizerActor verifiedOrganizer() {
        Actor actor = newUser(RoleName.ORGANIZER, RoleName.CUSTOMER);
        Organizer organizer = tx.execute(s -> {
            Organizer o = new Organizer(userRepository.findById(actor.id()).orElseThrow(), "Org " + UUID.randomUUID(), "biz@test.dev");
            o.setVerificationStatus(VerificationStatus.VERIFIED);
            return organizerRepository.save(o);
        });
        return new OrganizerActor(actor, organizer);
    }

    // ------------------------------------------------------------------ catalogue

    protected Venue venue(int capacity) {
        return tx.execute(s -> venueRepository.save(new Venue("Venue " + UUID.randomUUID(), "1 Test Road", "Testville", "Testland", capacity)));
    }

    /** A published event whose booking window is open now and which starts in 10 days. */
    protected Event publishedEvent(OrganizerActor organizer, int capacity) {
        return event(organizer, capacity, PublicationStatus.PUBLISHED);
    }

    protected Event event(OrganizerActor organizer, int capacity, PublicationStatus publication) {
        Venue venue = venue(Math.max(capacity, 100));
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return tx.execute(s -> {
            EventCategory category = eventCategoryRepository.findByCodeIgnoreCase("CONCERT").orElseThrow();
            Event e = new Event(organizerRepository.findById(organizer.organizer().getId()).orElseThrow(), category,
                    venue, "Event " + UUID.randomUUID());
            e.setStartsAt(now.plus(Duration.ofDays(10)));
            e.setEndsAt(now.plus(Duration.ofDays(10)).plus(Duration.ofHours(4)));
            e.setBookingOpensAt(now.minus(Duration.ofHours(1)));
            e.setBookingClosesAt(now.plus(Duration.ofDays(9)));
            e.setCapacity(capacity);
            e.setPublicationStatus(publication);
            if (publication == PublicationStatus.PUBLISHED) {
                e.setPublishedAt(now);
            }
            return eventRepository.save(e);
        });
    }

    protected TicketCategory ticketCategory(Event event, String price, int quantity, int maxPerCustomer) {
        return tx.execute(s -> {
            Event e = eventRepository.findById(event.getId()).orElseThrow();
            TicketCategory tc = ticketCategoryRepository.save(new TicketCategory(e, "Cat " + UUID.randomUUID().toString().substring(0, 8),
                    new BigDecimal(price), quantity, maxPerCustomer, e.getBookingOpensAt(), e.getBookingClosesAt()));
            e.setMinPrice(eventRepository.findMinActivePrice(e.getId()).orElse(null));
            return tc;
        });
    }

    /** Runs a COUNT/SUM query and returns a primitive (avoids boxed/unboxed assertion overload ambiguity). */
    protected long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value != null ? value : 0L;
    }

    protected int remaining(UUID ticketCategoryId) {
        return jdbc.queryForObject("SELECT remaining_quantity FROM ticket_categories WHERE id = ?", Integer.class, ticketCategoryId);
    }

    // ------------------------------------------------------------------ HTTP helpers

    protected ResultActions perform(MockHttpServletRequestBuilder request, Actor actor, Object body) throws Exception {
        if (actor != null) {
            request.header("Authorization", actor.bearer());
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    protected JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    protected JsonNode book(Actor customer, UUID eventId, UUID categoryId, int quantity) throws Exception {
        String body = "{\"eventId\":\"" + eventId + "\",\"items\":[{\"ticketCategoryId\":\"" + categoryId
                + "\",\"quantity\":" + quantity + "}]}";
        MvcResult result = mvc.perform(post("/api/v1/bookings").header("Authorization", customer.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return read(result);
    }

    protected JsonNode initiatePayment(Actor customer, UUID bookingId) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/payments").header("Authorization", customer.bearer())
                        .header("Idempotency-Key", "it-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookingId\":\"" + bookingId + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return read(result);
    }

    /** Books, pays and confirms; returns the booking JSON after confirmation. */
    protected JsonNode confirmedBooking(Actor customer, UUID eventId, UUID categoryId, int quantity) throws Exception {
        JsonNode booking = book(customer, eventId, categoryId, quantity);
        UUID bookingId = UUID.fromString(booking.get("id").asText());
        JsonNode payment = initiatePayment(customer, bookingId);
        mvc.perform(post("/api/v1/payments/" + payment.get("id").asText() + "/simulate-success")
                        .header("Authorization", customer.bearer()))
                .andExpect(status().isOk());
        MvcResult result = mvc.perform(get("/api/v1/bookings/" + bookingId).header("Authorization", customer.bearer()))
                .andExpect(status().isOk()).andReturn();
        return read(result);
    }

    protected List<JsonNode> ticketsOf(Actor customer, String bookingId) throws Exception {
        JsonNode page = read(mvc.perform(get("/api/v1/tickets?size=100").header("Authorization", customer.bearer()))
                .andExpect(status().isOk()).andReturn());
        List<JsonNode> tickets = new ArrayList<>();
        page.get("content").forEach(t -> {
            if (t.get("bookingId").asText().equals(bookingId)) {
                tickets.add(t);
            }
        });
        return tickets;
    }

    protected static String uuid(JsonNode node, String field) {
        return node.get(field).asText();
    }
}
