package com.aegis.event.seeder;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.event.dto.CreateEventRequest;
import com.aegis.event.dto.EventResponse;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.event.service.EventService;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Idempotent seeder that populates the AEGIS marketplace with realistic demo events
 * across Sports, Music, Comedy, Tech, and College categories.
 *
 * Adheres strictly to application rules:
 * - Uses existing EventService.createEvent API and validation logic.
 * - Authenticated with an authorized organizer (Role.ROLE_ORGANIZER).
 * - Every demo event is explicitly prefixed with [DEMO EVENT].
 * - Completely idempotent: checks eventRepository.existsByTitle() to prevent duplicates.
 * - Disabled by default (aegis.seeding.demo-events.enabled=false, matchIfMissing=false).
 * - Requires AEGIS_DEMO_ORGANIZER_PASSWORD when creating a new organizer account.
 * - Never modifies or resets existing organizer accounts.
 * - Does NOT create fake NFT tickets, fake resales, or fake on-chain transactions.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "aegis.seeding.demo-events.enabled",
        havingValue = "true",
        matchIfMissing = false
)
public class DemoEventSeeder implements ApplicationRunner {

    private static final int MIN_ORGANIZER_PASSWORD_LENGTH = 12;

    private final EventService eventService;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${aegis.seeding.demo-events.organizer-email:organizer@aegis.com}")
    private String demoOrganizerEmail = "organizer@aegis.com";

    @Value("${aegis.seeding.demo-events.organizer-password:}")
    private String demoOrganizerPassword;

    public record DemoEventSpec(
            String title,
            String venue,
            String description,
            long daysInFuture,
            String priceEth,
            int capacity
    ) {}

    public static final List<DemoEventSpec> DEMO_EVENTS = List.of(
            // ─── 1. Cricket & Sports (4 Events) ───
            new DemoEventSpec(
                    "IPL 2026: Royal Challengers Bengaluru vs Chennai Super Kings",
                    "M. Chinnaswamy Stadium, MG Road, Bengaluru",
                    "[DEMO EVENT] [Category: Sports] [Artwork: ipl-rcb-csk] The high-octane southern derby between RCB and CSK live under the Chinnaswamy floodlights. Verified anti-scalping NFT pass with real-time dynamic QR gate entry.",
                    30,
                    "0.08",
                    35000
            ),
            new DemoEventSpec(
                    "IPL 2026: Mumbai Indians vs Kolkata Knight Riders",
                    "Wankhede Stadium, Marine Drive, Mumbai",
                    "[DEMO EVENT] [Category: Sports] [Artwork: ipl-mi-kkr] Clash of champions at the iconic Wankhede Stadium. Roaring crowds, boundary fireworks, and verified blockchain ticketing.",
                    38,
                    "0.075",
                    33000
            ),
            new DemoEventSpec(
                    "ISL Championship Final 2026: Mohun Bagan vs Bengaluru FC",
                    "Salt Lake Stadium (VYBK), Bidhannagar, Kolkata",
                    "[DEMO EVENT] [Category: Sports] [Artwork: football-isl-final] The grand finale of Indian football. Two historic clubs battle for supremacy before 60,000 passionate supporters.",
                    45,
                    "0.04",
                    60000
            ),
            new DemoEventSpec(
                    "Premier Badminton League: India Open Super Series 2026",
                    "Indira Gandhi Indoor Arena, New Delhi",
                    "[DEMO EVENT] [Category: Sports] [Artwork: badminton-india-open] World-class smashes and lightning rallies featuring top international shuttlers battling for championship honors.",
                    25,
                    "0.03",
                    12000
            ),

            // ─── 2. Concerts & Music (4 Events) ───
            new DemoEventSpec(
                    "Sunburn Goa 2026: Neon Horizon EDM Arena",
                    "Vagator Beach Arena, North Goa",
                    "[DEMO EVENT] [Category: Music] [Artwork: sunburn-goa-edm] Asia's largest electronic dance music festival. Top global DJs, state-of-the-art pyrotechnics, and immersive visual stages on the shores of Goa.",
                    60,
                    "0.12",
                    25000
            ),
            new DemoEventSpec(
                    "Arijit Singh Symphony Live: Soulful Echoes Tour 2026",
                    "Jio World Garden, BKC, Mumbai",
                    "[DEMO EVENT] [Category: Music] [Artwork: arijit-singh-symphony] An unforgettable acoustic evening with Bollywood's voice of emotion accompanied by a 45-piece royal philharmonic orchestra.",
                    42,
                    "0.09",
                    15000
            ),
            new DemoEventSpec(
                    "Bollywood Rewind: 90s & 2000s Nostalgia Mega Concert",
                    "Jawaharlal Nehru Stadium, New Delhi",
                    "[DEMO EVENT] [Category: Music] [Artwork: bollywood-nostalgia] A 5-hour musical journey celebrating timeless Hindi cinema chartbusters with live celebrity singers and electrifying dance ensembles.",
                    50,
                    "0.05",
                    20000
            ),
            new DemoEventSpec(
                    "Indie Wave Festival: Prateek Kuhad, When Chai Met Toast & Friends",
                    "Jayamahal Palace Grounds, Bengaluru",
                    "[DEMO EVENT] [Category: Music] [Artwork: indie-wave-fest] Intimate open-air indie and folk-pop showcase beneath starlit Bengaluru skies with food trucks, acoustic sets, and artisan brews.",
                    20,
                    "0.045",
                    8000
            ),

            // ─── 3. Stand-up Comedy (2 Events) ───
            new DemoEventSpec(
                    "Laughter Therapy: All-Star Stand-Up Comedy Showcase",
                    "NCPA Tata Theatre, Nariman Point, Mumbai",
                    "[DEMO EVENT] [Category: Comedy] [Artwork: allstar-comedy-showcase] Top Indian stand-up comedians come together for an uncensored, razor-sharp evening of observational humor and crowd work.",
                    14,
                    "0.035",
                    1000
            ),
            new DemoEventSpec(
                    "The Late Night Comedy Underground Club",
                    "The Habitat, 1st Floor, Khar West, Mumbai",
                    "[DEMO EVENT] [Category: Comedy] [Artwork: late-night-comedy-club] Cozy, underground room comedy with surprise veteran sets, fresh experimental jokes, and unfiltered laughs.",
                    10,
                    "0.02",
                    250
            ),

            // ─── 4. Technology & Web3 (2 Events) ───
            new DemoEventSpec(
                    "ETHIndia & Web3 Builders Summit 2026",
                    "KTPO Exhibition Complex, Whitefield, Bengaluru",
                    "[DEMO EVENT] [Category: Tech] [Artwork: ethindia-web3-summit] Flagship Ethereum developer conference featuring 48-hour hackathons, protocol researchers, zero-knowledge workshops, and founder pitches.",
                    75,
                    "0.025",
                    3500
            ),
            new DemoEventSpec(
                    "AI Horizons: GenAI & Autonomous Agents Developer Expo",
                    "Hyderabad International Convention Centre (HICC), Hyderabad",
                    "[DEMO EVENT] [Category: Tech] [Artwork: ai-horizons-expo] Deep-dive technical conference on multimodal models, LLM orchestration, agentic architectures, and enterprise AI deployment.",
                    85,
                    "0.03",
                    2500
            ),

            // ─── 5. College & Entertainment (2 Events) ───
            new DemoEventSpec(
                    "Mood Indigo 2026: Asia's Premier College Cultural Festival",
                    "IIT Bombay Campus, Powai, Mumbai",
                    "[DEMO EVENT] [Category: College] [Artwork: mood-indigo-iitb] Four days of pure creative energy: pro-nights with global artists, battle of the bands, dramatic arts, fashion runways, and street dance.",
                    90,
                    "0.015",
                    18000
            ),
            new DemoEventSpec(
                    "Apex Arena: National Esports & Gaming Championship 2026",
                    "Manpho Convention Centre, Manyata, Bengaluru",
                    "[DEMO EVENT] [Category: College] [Artwork: apex-esports-championship] High-stakes gaming tournament featuring collegiate and pro esports showdowns in Valorant, BGMI, and EA FC with cosplay arenas.",
                    35,
                    "0.02",
                    5000
            )
    );

    @Override
    public void run(ApplicationArguments args) {
        seedDemoEvents();
    }

    public synchronized int seedDemoEvents() {
        log.info("Checking AEGIS marketplace demo event seeding status...");

        // 1. Resolve or initialize an authorized organizer user
        User organizer = resolveOrganizerUser();
        UserPrincipal principal = UserPrincipal.create(organizer);

        int createdCount = 0;
        int skippedCount = 0;

        for (DemoEventSpec spec : DEMO_EVENTS) {
            if (eventRepository.existsByTitle(spec.title())) {
                skippedCount++;
                continue;
            }

            // Convert ETH to atomic wei (1 ETH = 10^18 wei)
            BigInteger priceInWei = new BigDecimal(spec.priceEth())
                    .multiply(new BigDecimal("1000000000000000000"))
                    .toBigInteger();

            Instant eventDate = Instant.now().plus(Duration.ofDays(spec.daysInFuture()));

            CreateEventRequest request = CreateEventRequest.builder()
                    .title(spec.title())
                    .description(spec.description())
                    .venue(spec.venue())
                    .eventDate(eventDate)
                    .ticketPrice(priceInWei)
                    .maxTickets(spec.capacity())
                    .status(EventStatus.ACTIVE)
                    .build();

            try {
                EventResponse created = eventService.createEvent(principal, request);
                log.info("Successfully seeded demo event ID {}: '{}' (Price: {} ETH, Capacity: {})",
                        created.getId(), created.getTitle(), spec.priceEth(), created.getMaxTickets());
                createdCount++;
            } catch (Exception ex) {
                log.error("Failed to seed demo event '{}': {}", spec.title(), ex.getMessage(), ex);
            }
        }

        log.info("AEGIS Demo Event Seeding Complete: {} created, {} already existed.",
                createdCount, skippedCount);
        return createdCount;
    }

    private User resolveOrganizerUser() {
        String targetEmail = (demoOrganizerEmail == null || demoOrganizerEmail.isBlank())
                ? "organizer@aegis.com"
                : demoOrganizerEmail.trim();

        // Reuse an existing organizer without modifying or resetting credentials
        return userRepository.findByEmail(targetEmail)
                .or(() -> userRepository.findByEmail("organizer@aegis.com"))
                .or(() -> userRepository.findByEmail("admin@aegis.com"))
                .orElseGet(() -> {
                    String validatedPassword = requireValidOrganizerPassword();
                    log.info("No existing organizer found for seeding. Initializing '{}' with ROLE_ORGANIZER...", targetEmail);
                    User newOrganizer = User.builder()
                            .email(targetEmail)
                            .fullName("AEGIS Event Organizer")
                            .passwordHash(passwordEncoder.encode(validatedPassword))
                            .role(Role.ROLE_ORGANIZER)
                            .build();
                    return userRepository.save(newOrganizer);
                });
    }

    private String requireValidOrganizerPassword() {
        if (demoOrganizerPassword == null || demoOrganizerPassword.isBlank()) {
            throw new IllegalStateException(
                    "Demo event seeding is enabled and no existing organizer account was found. "
                            + "Configure AEGIS_DEMO_ORGANIZER_PASSWORD (aegis.seeding.demo-events.organizer-password) "
                            + "with at least " + MIN_ORGANIZER_PASSWORD_LENGTH + " characters."
            );
        }
        String trimmed = demoOrganizerPassword.trim();
        if (trimmed.length() < MIN_ORGANIZER_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "Configured AEGIS_DEMO_ORGANIZER_PASSWORD (aegis.seeding.demo-events.organizer-password) "
                            + "must be at least " + MIN_ORGANIZER_PASSWORD_LENGTH + " characters long."
            );
        }
        return demoOrganizerPassword;
    }
}

