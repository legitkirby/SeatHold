package com.seathold.event.config;

import com.seathold.event.entity.Event;
import com.seathold.event.service.EventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Seeds a realistic demo catalogue on first run.
 *
 * This is SEED / DEMO data. The events, venues and performers below are
 * fictional placeholders that exist only to make the booking flow feel real —
 * they are not confirmed real-world events and carry no official affiliation.
 * Cover artwork is openly-licensed photography (see public/art/credits.json).
 *
 * The seeder only runs when t_event is empty, so it never overwrites an
 * existing catalogue.
 */
@Component
public class EventCatalogSeed implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EventCatalogSeed.class);

    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public EventCatalogSeed(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM t_event", Integer.class);
        if (count != null && count > 0) {
            log.info("Event catalogue already has {} rows — skipping demo seed.", count);
            return;
        }
        List<Event> events = catalogue();
        jdbc.update("DELETE FROM t_seat");
        jdbc.update("DELETE FROM t_event");
        Random rnd = new Random(20261215L);

        String seatSql = "INSERT INTO t_seat (event_id, row_no, col_no, price, status, hold_ref) VALUES (?,?,?,?,?,NULL)";
        for (Event e : events) {
            jdbc.update("INSERT INTO t_event " +
                    "(name, venue, city, category, description, image_url, start_time, status, price, rows_count, cols_count) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    e.getName(), e.getVenue(), e.getCity(), e.getCategory(), e.getDescription(), e.getImageUrl(),
                    e.getStartTime(), e.getStatus(), e.getPrice(), e.getRowsCount(), e.getColsCount());
            Long id = jdbc.queryForObject("SELECT MAX(id) FROM t_event", Long.class);

            int rows = e.getRowsCount(), cols = e.getColsCount();
            List<Object[]> batch = new ArrayList<>(rows * cols);
            for (int r = 1; r <= rows; r++) {
                BigDecimal price = EventService.tierPrice(e.getPrice(), r, rows);
                for (int c = 1; c <= cols; c++) {
                    // ~12% of seats are pre-sold so the map shows real availability
                    String status = rnd.nextInt(100) < 12 ? "SOLD" : "AVAILABLE";
                    batch.add(new Object[]{id, r, c, price, status});
                }
            }
            jdbc.batchUpdate(seatSql, batch);
        }
        log.info("Seeded {} demo events with seats. Data is fictional demo content.", events.size());
    }

    // ---- catalogue definition -------------------------------------------------

    private record Ev(String name, String category, String city, String venue, String image,
                      int days, int hour, int minute, double price, int rows, int cols, String description) {}

    private static final LocalDate BASE = LocalDate.now();

    private List<Event> catalogue() {
        List<Ev> defs = List.of(
            // ---- football ----
            new Ev("Harbour City FC vs Capital United", "football", "Shanghai", "Pudong Football Stadium", "/art/football-1.jpg", 4, 19, 30, 88, 26, 30, "A top-of-the-table league clash under the floodlights, with both sides chasing a decisive three points."),
            new Ev("Pearl River FC vs Mount Tai Athletic", "football", "Guangzhou", "Tianhe Stadium", "/art/football-2.jpg", 6, 20, 0, 68, 24, 28, "Rivals meet in a fiercely contested derby with a place in the title race on the line."),
            new Ev("Bamboo Grove FC vs Three Rivers", "football", "Chengdu", "Phoenix Hill Stadium", "/art/football-3.jpg", 9, 19, 35, 58, 22, 26, "An evening league fixture known for its attacking football and raucous home end."),
            new Ev("Stone Gate City vs Coastal Rovers", "football", "Nanjing", "Nanjing Olympic Sports Centre", "/art/football-4.jpg", 12, 19, 30, 45, 20, 24, "Two well-matched sides play out a tense cup night in front of a full house."),
            new Ev("Bay City FC vs Harbour City FC", "football", "Shenzhen", "Shenzhen Universiade Sports Centre", "/art/football-5.jpg", 15, 19, 30, 52, 22, 26, "A fast, physical league match with everything to play for in the closing weeks."),
            new Ev("Coastal Rovers vs Pearl River FC", "football", "Shenzhen", "Coastal Bay Stadium", "/art/football-6.jpg", 18, 19, 30, 62, 22, 26, "A coastal derby with a lively away following and a hostile, close-quarters atmosphere."),
            new Ev("Mount Tai Athletic vs Stone Gate City", "football", "Jinan", "Jinan Olympic Sports Centre", "/art/football-7.jpg", 24, 19, 0, 48, 20, 24, "A midweek league fixture under the lights with both sides desperate for points."),
            new Ev("Capital United vs Bamboo Grove FC", "football", "Beijing", "Beijing National Stadium", "/art/football-8.jpg", 29, 20, 0, 75, 24, 28, "A showcase night at the national stadium, with a full house and a cup-final feel."),

            // ---- basketball ----
            new Ev("Shanghai Sharks vs Northern Leopards", "basketball", "Shanghai", "Yuanshen Sports Centre", "/art/basketball-1.jpg", 3, 19, 35, 90, 18, 22, "Elite league basketball with end-to-end pace, big dunks and a deafening home crowd."),
            new Ev("Capital Ducks vs Southern Tigers", "basketball", "Beijing", "Wukesong Arena", "/art/basketball-2.jpg", 5, 19, 35, 110, 20, 24, "A heavyweight matchup between two championship contenders, live from the capital."),
            new Ev("Golden Bulls vs Bay Leopards", "basketball", "Hangzhou", "Hangzhou Sports Centre", "/art/basketball-3.jpg", 8, 19, 35, 75, 18, 20, "Sharp shooting and relentless defence in a must-win conference game."),
            new Ev("Flying Tigers vs Loong Lions", "basketball", "Suzhou", "Suzhou Olympic Sports Centre", "/art/basketball-4.jpg", 11, 19, 35, 65, 16, 20, "A close, physical contest between two of the league's most exciting young rosters."),
            new Ev("Northern Leopards vs Golden Bulls", "basketball", "Tianjin", "Tianjin Sports Centre", "/art/basketball-5.jpg", 14, 19, 35, 70, 18, 20, "Two fast-paced rosters trade blows in a game that could swing the playoff race."),
            new Ev("Southern Tigers vs Flying Tigers", "basketball", "Dongguan", "Dongguan Basketball Centre", "/art/basketball-6.jpg", 20, 19, 35, 85, 20, 22, "A rivalry renewed in front of one of the league's loudest and most partisan crowds."),

            // ---- tennis ----
            new Ev("International Masters — Semi-Finals", "tennis", "Shanghai", "Qizhong Forest Sports City Arena", "/art/tennis-1.jpg", 7, 14, 0, 120, 16, 18, "The last four do battle for a place in the final of one of the season's flagship hard-court events."),
            new Ev("National Open — Quarter-Finals", "tennis", "Beijing", "National Tennis Centre", "/art/tennis-2.jpg", 10, 13, 0, 95, 16, 18, "Day-session quarter-finals featuring the tour's biggest names on centre court."),
            new Ev("Bay Open — Finals", "tennis", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/tennis-3.jpg", 14, 15, 0, 80, 14, 16, "A showpiece final under the lights with the trophy on the line."),
            new Ev("Highland Open — Day Session", "tennis", "Chengdu", "Sichuan International Tennis Centre", "/art/tennis-4.jpg", 18, 13, 30, 55, 14, 16, "A full day of first-round action across the outside and show courts."),
            new Ev("Bay Open — Doubles Final", "tennis", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/tennis-5.jpg", 16, 15, 0, 70, 14, 16, "The doubles specialists take centre stage in a fast, tactical final."),
            new Ev("Highland Open — Finals", "tennis", "Chengdu", "Sichuan International Tennis Centre", "/art/tennis-6.jpg", 22, 14, 0, 90, 16, 18, "A weekend finale with the season's in-form players chasing the title."),

            // ---- motorsport ----
            new Ev("Grand Prix of China — Race Day", "motorsport", "Shanghai", "Shanghai International Circuit", "/art/motorsport-1.jpg", 21, 14, 0, 240, 20, 24, "Lights out on the season's headline race, with grandstand views of the main straight and pit lane."),
            new Ev("Electric Prix — Round 4", "motorsport", "Guangzhou", "Guangzhou International Circuit", "/art/motorsport-2.jpg", 25, 13, 0, 160, 18, 22, "All-electric racing on a tight street-style circuit where overtaking is everything."),
            new Ev("Coastal GT Cup — Qualifying", "motorsport", "Shenzhen", "Shenzhen Motor Park", "/art/motorsport-3.jpg", 28, 11, 0, 130, 16, 20, "Grid-setting qualifying as GT teams push flat out for pole position."),
            new Ev("National Rally — Finals", "motorsport", "Chengdu", "Longquan Circuit", "/art/motorsport-4.jpg", 32, 10, 0, 90, 16, 20, "Championship-deciding rally stages across a fast, undulating hillside course."),
            new Ev("Grand Prix of China — Qualifying", "motorsport", "Shanghai", "Shanghai International Circuit", "/art/motorsport-5.jpg", 20, 15, 0, 150, 20, 24, "One lap decides the grid — watch the teams push their machines right to the limit."),
            new Ev("Coastal GT Cup — Race Day", "motorsport", "Shenzhen", "Shenzhen Motor Park", "/art/motorsport-6.jpg", 34, 13, 0, 140, 18, 22, "A full day of GT racing with pit-lane access and grandstand views of every overtake."),

            // ---- esports ----
            new Ev("Pro League Summer Finals", "esports", "Shanghai", "Mercedes-Benz Arena", "/art/esports-1.jpg", 8, 17, 0, 70, 20, 24, "The region's best teams meet on the main stage for the summer split title."),
            new Ev("Champions Series — Group Stage", "esports", "Beijing", "National Convention Center", "/art/esports-2.jpg", 13, 16, 0, 60, 18, 22, "International squads open their campaign in a packed group stage."),
            new Ev("Global Masters — Grand Final", "esports", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/esports-3.jpg", 19, 15, 0, 65, 18, 22, "A best-of-five final broadcast to a worldwide audience, live in the arena."),
            new Ev("Champions Series — Playoffs", "esports", "Chengdu", "Chengdu Financial City Arena", "/art/esports-4.jpg", 21, 16, 0, 55, 18, 22, "Knockout rounds where a single mistake ends a team's run at the title."),
            new Ev("Pro League Summer — Week 6", "esports", "Shanghai", "Shanghai E-Sports Centre", "/art/esports-5.jpg", 26, 17, 0, 45, 16, 20, "Mid-season league play with the playoff seeding tightening at every turn."),

            // ---- boxing / MMA ----
            new Ev("World Title Boxing Night", "boxing", "Shanghai", "Mercedes-Benz Arena", "/art/boxing-1.jpg", 16, 20, 0, 150, 16, 18, "A stacked card headlined by a world-title bout and a night of championship boxing."),
            new Ev("Fight Night — Main Event", "boxing", "Beijing", "Cadillac Arena", "/art/boxing-2.jpg", 23, 20, 30, 130, 16, 18, "Mixed-martial-arts stars collide over five rounds in a sold-out arena."),
            new Ev("Fight Night — Co-Main Event", "boxing", "Guangzhou", "Guangzhou Gymnasium", "/art/boxing-3.jpg", 27, 20, 0, 110, 16, 18, "A stacked undercard building to a headline bout that has divided the pundits."),
            new Ev("World Title Boxing Night — Rematch", "boxing", "Shenzhen", "Shenzhen Universiade Sports Centre", "/art/boxing-4.jpg", 33, 20, 30, 170, 18, 20, "The rematch everyone asked for, with the belt and a legacy on the line."),

            // ---- volleyball ----
            new Ev("Women's Nations Clash", "volleyball", "Beijing", "Capital Indoor Stadium", "/art/volleyball-1.jpg", 5, 19, 30, 60, 16, 18, "A hard-hitting international women's fixture with a place in the final at stake."),
            new Ev("Nations League — Finals", "volleyball", "Shanghai", "Luwan Sports Centre", "/art/volleyball-2.jpg", 17, 19, 0, 70, 16, 18, "The league's standout teams compete for the title across a weekend of matches."),
            new Ev("Men's Nations Clash", "volleyball", "Chengdu", "Chengdu University Town Sports Centre", "/art/volleyball-3.jpg", 12, 19, 30, 55, 16, 18, "A high-tempo international fixture with a raucous, drum-led crowd."),
            new Ev("Nations League — Semi-Finals", "volleyball", "Guangzhou", "Guangzhou Sports Centre", "/art/volleyball-4.jpg", 24, 19, 0, 65, 16, 18, "The last four meet for a shot at the title in a packed arena."),

            // ---- concerts ----
            new Ev("Aurora Sky — Neon Tour", "concert", "Shanghai", "Mercedes-Benz Arena", "/art/concert-1.jpg", 2, 20, 0, 180, 20, 24, "A full-production arena show with a towering stage, lasers and a setlist spanning four albums."),
            new Ev("The Paper Lanterns — Live", "concert", "Beijing", "Cadillac Arena", "/art/concert-2.jpg", 4, 20, 0, 150, 20, 24, "The indie four-piece bring their celebrated live show to the capital."),
            new Ev("Midnight Echo — World Tour", "concert", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/concert-3.jpg", 7, 20, 0, 160, 20, 24, "A greatest-hits tour with an elaborate light show and a huge singalong finale."),
            new Ev("Lian He — Acoustic Sessions", "concert", "Chengdu", "Chengdu City Music Hall", "/art/concert-4.jpg", 9, 19, 30, 90, 18, 20, "An intimate stripped-back set in a warm, close-up concert-hall setting."),
            new Ev("Vortex — Electronic Night", "concert", "Guangzhou", "Guangzhou Gymnasium", "/art/concert-5.jpg", 11, 21, 0, 120, 18, 22, "A late-night DJ set with booming sound, strobes and a packed dancefloor."),
            new Ev("Golden Classics — Orchestra Gala", "concert", "Hangzhou", "Hangzhou Grand Theatre", "/art/concert-6.jpg", 14, 19, 30, 140, 18, 20, "A full orchestra performs beloved classics in one sweeping evening of music."),
            new Ev("Heartbeat — Pop Live", "concert", "Nanjing", "Nanjing Youth Olympic Sports Park", "/art/concert-7.jpg", 16, 20, 0, 130, 18, 22, "Chart-topping pop performed with a live band and a spectacular stage design."),
            new Ev("The Rooftop Band — Indie Night", "concert", "Wuhan", "Wuhan Sports Centre", "/art/concert-8.jpg", 19, 20, 0, 85, 16, 20, "A buzzing indie night with a tight band and a devoted hometown crowd."),
            new Ev("Soul & Silk — Jazz Evening", "concert", "Shanghai", "Shanghai Concert Hall", "/art/concert-9.jpg", 22, 19, 30, 75, 16, 18, "Smooth jazz and soul in the city's most elegant listening room."),
            new Ev("Solaris — Rock Anthems", "concert", "Xi'an", "Xi'an Olympic Sports Centre", "/art/concert-10.jpg", 26, 20, 0, 110, 18, 22, "A deafening night of rock anthems, big riffs and a roaring crowd."),
            new Ev("Neon Harbour — Synth Live", "concert", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/concert-11.jpg", 5, 20, 30, 125, 18, 22, "Retro synths and modern production collide in a glowing, late-night set."),
            new Ev("The Northern Lights — Arena Tour", "concert", "Beijing", "Wukesong Arena", "/art/concert-12.jpg", 12, 20, 0, 170, 20, 24, "A stadium-scale production with a revolving stage and a choir-backed finale."),
            new Ev("Coastal Folk — Acoustic Night", "concert", "Xiamen", "Xiamen International Conference Centre", "/art/concert-13.jpg", 17, 19, 30, 80, 16, 20, "Warm acoustic arrangements and close harmonies in an intimate hall."),
            new Ev("Pulse — Dance Anthems Live", "concert", "Guangzhou", "Guangzhou Gymnasium", "/art/concert-14.jpg", 23, 21, 0, 135, 18, 22, "A high-energy night of dance anthems with a full live band and a dazzling light rig."),

            // ---- festivals ----
            new Ev("Skyline Music Festival — Day 1", "festival", "Shanghai", "Shanghai Expo Park", "/art/festival-1.jpg", 20, 12, 0, 130, 24, 28, "A full day of music across multiple stages, from midday until the headline set at dusk."),
            new Ev("Riversound Festival — Weekend", "festival", "Chengdu", "Chengdu Open Air Park", "/art/festival-2.jpg", 24, 12, 0, 120, 24, 28, "Two days of performances beside the river, with food, markets and a late-night stage."),
            new Ev("Coastline Beats — Beach Festival", "festival", "Shenzhen", "Dameisha Coast Park", "/art/festival-3.jpg", 27, 13, 0, 100, 22, 26, "An open-air beach festival with sand between your toes and the sea as a backdrop."),
            new Ev("Mountain Echo Festival", "festival", "Beijing", "Yanqi Lake Park", "/art/festival-4.jpg", 30, 12, 0, 115, 22, 26, "Lakeside stages, mountain views and a line-up that runs late into the night."),
            new Ev("Electric Valley — Two-Day Pass", "festival", "Hangzhou", "Qiandao Lake", "/art/festival-5.jpg", 34, 12, 0, 140, 24, 28, "A two-day electronic festival with immersive stage design and after-dark programming."),
            new Ev("Harvest Fields Festival", "festival", "Chengdu", "Chengdu Rural Music Park", "/art/festival-6.jpg", 38, 12, 0, 110, 22, 26, "Folk, roots and indie across three stages in the fields outside the city."),
            new Ev("Harbour Lights Festival", "festival", "Xiamen", "Xiamen Coastal Park", "/art/festival-7.jpg", 42, 13, 0, 125, 24, 28, "A waterfront festival running from the afternoon into a lantern-lit night."),
            new Ev("Northern Peaks Festival", "festival", "Beijing", "Yanqing Mountain Park", "/art/festival-8.jpg", 47, 12, 0, 150, 24, 28, "A weekend of music in the mountains, with camping and a headline set under the stars."),

            // ---- theatre ----
            new Ev("Swan Lake — Ballet", "theatre", "Shanghai", "Shanghai Grand Theatre", "/art/theatre-1.jpg", 3, 19, 30, 100, 16, 18, "The timeless ballet, performed by a full company with a live orchestra."),
            new Ev("The Phantom Returns — Musical", "theatre", "Beijing", "Beijing Poly Theatre", "/art/theatre-2.jpg", 6, 19, 30, 120, 16, 18, "A lavish musical with soaring songs, grand sets and a breathtaking finale."),
            new Ev("A Midsummer Night's Dream — Play", "theatre", "Guangzhou", "Guangzhou Opera House", "/art/theatre-3.jpg", 10, 19, 30, 90, 16, 18, "Shakespeare's comedy reimagined in a vivid, fast-moving staging."),
            new Ev("Tosca — Opera", "theatre", "Hangzhou", "Hangzhou Grand Theatre", "/art/theatre-4.jpg", 13, 19, 30, 110, 16, 18, "A passionate opera in three acts, sung in the original Italian with surtitles."),
            new Ev("Riverdance — Dance Spectacular", "theatre", "Shenzhen", "Shenzhen Cultural Centre", "/art/theatre-5.jpg", 18, 19, 30, 95, 16, 18, "A thunderous celebration of dance, live music and precision footwork."),
            new Ev("Hamlet — Modern Staging", "theatre", "Chengdu", "Chengdu Theatre", "/art/theatre-6.jpg", 21, 19, 30, 80, 14, 16, "A bold contemporary staging of Shakespeare's tragedy in an intimate house."),
            new Ev("Carmen — Opera", "theatre", "Beijing", "National Centre for the Performing Arts", "/art/theatre-7.jpg", 26, 19, 30, 115, 16, 18, "Bizet's opera performed in full, with a live orchestra and a large chorus."),
            new Ev("The Nutcracker — Ballet", "theatre", "Shenzhen", "Shenzhen Grand Theatre", "/art/theatre-8.jpg", 30, 19, 30, 105, 16, 18, "A festive ballet favourite, staged with a full company and rich, hand-painted sets."),

            // ---- comedy ----
            new Ev("Late Night Laughs — Stand-Up", "comedy", "Shanghai", "Shanghai Comedy Club", "/art/comedy-1.jpg", 2, 20, 30, 45, 12, 14, "A rotating line-up of the city's sharpest stand-ups in an intimate club room."),
            new Ev("The Punchline Tour", "comedy", "Beijing", "Beijing Comedy Theatre", "/art/comedy-2.jpg", 5, 20, 0, 50, 12, 16, "A touring headline set from one of the country's most in-demand comedians."),
            new Ev("Open Mic Champions — Final", "comedy", "Shenzhen", "Shenzhen Small Theatre", "/art/comedy-3.jpg", 8, 20, 0, 40, 12, 14, "The best new comics battle it out for the season's open-mic crown."),
            new Ev("Improv All-Stars", "comedy", "Guangzhou", "Guangzhou Comedy House", "/art/comedy-4.jpg", 12, 20, 0, 42, 12, 14, "A completely unscripted show built from audience suggestions — no two nights alike."),
            new Ev("One Man Show", "comedy", "Chengdu", "Chengdu Comedy Bar", "/art/comedy-5.jpg", 15, 20, 30, 38, 10, 12, "An hour of storytelling and punchlines from a singular comedic voice."),
            new Ev("The Roast Room — Live", "comedy", "Hangzhou", "Hangzhou Comedy Loft", "/art/comedy-6.jpg", 19, 20, 30, 44, 12, 14, "Sharp, fast and unafraid — a rotating cast takes aim at the week's headlines."),
            new Ev("Comedy Gala — Best of the Fest", "comedy", "Chongqing", "Chongqing Comedy Theatre", "/art/comedy-7.jpg", 28, 20, 0, 48, 12, 16, "The festival's standout acts share one stage for a single, riotous night."),

            // ---- live shows & variety ----
            new Ev("Grand Cirque — Aerial Spectacular", "live", "Shanghai", "Mercedes-Benz Arena", "/art/live-1.jpg", 9, 19, 0, 95, 18, 20, "A jaw-dropping circus production with aerialists, acrobats and live music."),
            new Ev("Illusion — The Magic Show", "live", "Beijing", "Beijing Tianqiao Theatre", "/art/live-2.jpg", 13, 19, 30, 85, 16, 18, "Mind-bending illusions and close-up magic in a fully staged evening show."),
            new Ev("Variety Nights — Live Show", "live", "Guangzhou", "Guangzhou Sun Yat-sen Hall", "/art/live-3.jpg", 17, 19, 30, 70, 16, 18, "A mixed bill of music, comedy and spectacle for the whole family."),
            new Ev("Cirque Arena Tour", "live", "Shenzhen", "Shenzhen Bay Sports Centre", "/art/live-4.jpg", 22, 19, 0, 130, 18, 20, "A touring arena circus with a huge cast, live band and breathtaking staging."),
            new Ev("Luminance — Light & Dance Show", "live", "Chengdu", "Chengdu City Music Hall", "/art/live-5.jpg", 15, 19, 30, 90, 16, 18, "A production blending projection, dance and live percussion into one spectacle."),
            new Ev("Grand Cirque — Winter Tour", "live", "Beijing", "Beijing Workers' Stadium", "/art/live-6.jpg", 29, 19, 0, 120, 18, 20, "An arena-sized circus with acrobats, aerialists and a live orchestra."),

            // ---- cultural ----
            new Ev("New Year Gala Concert", "cultural", "Beijing", "National Centre for the Performing Arts", "/art/cultural-1.jpg", 11, 19, 30, 100, 16, 18, "A celebratory gala of orchestral music marking the season in grand style."),
            new Ev("Silk Road Heritage — Dance", "cultural", "Xi'an", "Xi'an Grand Theatre", "/art/cultural-2.jpg", 14, 19, 30, 80, 14, 16, "A dance production tracing the storied Silk Road through movement and music."),
            new Ev("Peking Opera Classics", "cultural", "Beijing", "Mei Lanfang Grand Theatre", "/art/cultural-3.jpg", 19, 19, 30, 60, 14, 16, "Traditional Peking Opera performed in full costume with surtitles."),
            new Ev("Lantern Festival Showcase", "cultural", "Nanjing", "Nanjing Cultural Centre", "/art/cultural-4.jpg", 23, 18, 30, 55, 14, 16, "An evening of folk performance and lantern-lit celebration for the whole city."),
            new Ev("Dragon Boat Festival Gala", "cultural", "Guangzhou", "Guangzhou Opera House", "/art/cultural-5.jpg", 27, 19, 0, 70, 14, 16, "Drumming, dance and song celebrating the festival in a landmark hall."),
            new Ev("Court Music of the Dynasties", "cultural", "Xi'an", "Shaanxi Grand Theatre", "/art/cultural-6.jpg", 35, 19, 30, 65, 14, 16, "An evening of ancient court music performed on period instruments.")
        );

        List<Event> out = new ArrayList<>(defs.size());
        int i = 0;
        for (Ev d : defs) {
            Event e = new Event();
            e.setName(d.name());
            e.setCategory(d.category());
            e.setCity(d.city());
            e.setVenue(d.venue());
            e.setImageUrl(d.image());
            e.setDescription(d.description());
            e.setStartTime(LocalDateTime.of(BASE.plusDays(d.days()), LocalTime.of(d.hour(), d.minute())));
            e.setStatus("ON_SALE");
            e.setPrice(BigDecimal.valueOf(d.price()).setScale(2, RoundingMode.HALF_UP));
            e.setRowsCount(d.rows());
            e.setColsCount(d.cols());
            out.add(e);
            i++;
        }
        return out;
    }
}
