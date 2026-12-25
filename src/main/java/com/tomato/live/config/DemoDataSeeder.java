package com.tomato.live.config;

import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.entity.*;
import com.tomato.live.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Seeds sample restaurants, menu items, and non-production local demo actors when app.seed.enabled=true
 * and the database is empty. Every seeded catalog record carries demoData=true so the UI distinguishes
 * development demo entries from real production data. Never runs in automated tests (app.seed.enabled=false).
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final MenuItemRepository menuItemRepository;
    private final RiderGeoStore riderGeoStore;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(UserRepository userRepository,
                          CustomerRepository customerRepository,
                          RestaurantRepository restaurantRepository,
                          RiderRepository riderRepository,
                          MenuItemRepository menuItemRepository,
                          RiderGeoStore riderGeoStore,
                          PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.menuItemRepository = menuItemRepository;
        this.riderGeoStore = riderGeoStore;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0 || restaurantRepository.count() > 0) {
            return;
        }

        String demoPass = passwordEncoder.encode("demo1234");

        // Admin
        userRepository.save(new User(UUID.randomUUID().toString(), "admin_demo", demoPass, Role.ADMIN, "admin-demo"));

        // Customer
        String custUid = UUID.randomUUID().toString();
        Customer customer = customerRepository.save(new Customer("cust-demo", "Aarav Sharma", "+91-9876543210", 12.9765, 77.5993, custUid));
        userRepository.save(new User(custUid, "customer_demo", demoPass, Role.CUSTOMER, customer.getId()));

        // Restaurants + Menus (explicitly marked demoData = true)
        String rest1Uid = UUID.randomUUID().toString();
        Restaurant r1 = restaurantRepository.save(new Restaurant(
                "rest-spice", "Spice Garden Bistro", "North Indian, Biryani, Mughlai",
                4.7, 550, "Indiranagar", "/images/rest-spice.jpg", true,
                12.9716, 77.5946, 14, rest1Uid));
        userRepository.save(new User(rest1Uid, "restaurant_demo", demoPass, Role.RESTAURANT, r1.getId()));

        String rest2Uid = UUID.randomUUID().toString();
        Restaurant r2 = restaurantRepository.save(new Restaurant(
                "rest-basil", "Fresh Basil Pizza Co.", "Italian, Wood-Fired Pizza",
                4.6, 650, "Koramangala", "/images/rest-pizza.jpg", true,
                12.9752, 77.5910, 12, rest2Uid));
        userRepository.save(new User(rest2Uid, "restaurant_basil", demoPass, Role.RESTAURANT, r2.getId()));

        String rest3Uid = UUID.randomUUID().toString();
        Restaurant r3 = restaurantRepository.save(new Restaurant(
                "rest-dosa", "Dakshin Tiffin Express", "South Indian, Dosa, Coffee",
                4.8, 280, "Jayanagar", "/images/rest-dosa.jpg", true,
                12.9690, 77.5980, 10, rest3Uid));
        userRepository.save(new User(rest3Uid, "restaurant_dosa", demoPass, Role.RESTAURANT, r3.getId()));

        String rest4Uid = UUID.randomUUID().toString();
        Restaurant r4 = restaurantRepository.save(new Restaurant(
                "rest-bowl", "Green Bowl & Grill", "Healthy Bowls, Salads, Grill",
                4.5, 500, "MG Road", "/images/rest-bowl.jpg", true,
                12.9780, 77.6020, 11, rest4Uid));
        userRepository.save(new User(rest4Uid, "restaurant_bowl", demoPass, Role.RESTAURANT, r4.getId()));

        menuItemRepository.saveAll(List.of(
                new MenuItem("item-sp-1", r1.getId(), "Hyderabadi Dum Biryani",
                        "Aromatic aged basmati rice slow-cooked with saffron and spices",
                        "Biryani", new BigDecimal("299.00"), 4.9, false, true, "/images/rest-spice.jpg"),
                new MenuItem("item-sp-2", r1.getId(), "Charred Paneer Tikka",
                        "Smoky tandoor-grilled cottage cheese skewers with mint chutney",
                        "Mains", new BigDecimal("249.00"), 4.8, true, true, "/images/dish-paneer.jpg"),
                new MenuItem("item-sp-3", r1.getId(), "Butter Garlic Naan",
                        "Tandoor-baked flatbread brushed with roasted garlic butter",
                        "Breads", new BigDecimal("69.00"), 4.6, true, true, "/images/rest-spice.jpg"),
                new MenuItem("item-sp-4", r1.getId(), "Alphonso Mango Lassi",
                        "Chilled Alphonso mango yogurt smoothie with crushed pistachios",
                        "Beverages", new BigDecimal("119.00"), 4.7, true, true, "/images/hero-feast.jpg"),

                new MenuItem("item-pz-1", r2.getId(), "San Marzano Margherita",
                        "Wood-fired sourdough crust, crushed San Marzano tomatoes & fresh basil",
                        "Pizza", new BigDecimal("349.00"), 4.8, true, true, "/images/rest-pizza.jpg"),
                new MenuItem("item-pz-2", r2.getId(), "Smoked Peri-Peri Chicken Pizza",
                        "Charred peri-peri chicken, roasted peppers & fresh mozzarella",
                        "Pizza", new BigDecimal("429.00"), 4.7, false, true, "/images/rest-pizza.jpg"),
                new MenuItem("item-pz-3", r2.getId(), "Truffle Parmesan Fries",
                        "Crispy shoestring fries tossed in herb oil & aged parmesan",
                        "Sides", new BigDecimal("179.00"), 4.5, true, true, "/images/hero-feast.jpg"),

                new MenuItem("item-ds-1", r3.getId(), "Ghee Roast Masala Dosa",
                        "Crisp golden crepe with spiced potato mash & 3 fresh chutneys",
                        "South Indian", new BigDecimal("149.00"), 4.9, true, true, "/images/rest-dosa.jpg"),
                new MenuItem("item-ds-2", r3.getId(), "Poddi Idli Platter",
                        "Steamed rice cakes tossed in gunpowder spice & pure cow ghee",
                        "South Indian", new BigDecimal("119.00"), 4.7, true, true, "/images/rest-dosa.jpg"),
                new MenuItem("item-ds-3", r3.getId(), "Traditional Filter Kaapi",
                        "Frothy Chikmagalur decoction coffee served in a brass tumbler",
                        "Beverages", new BigDecimal("59.00"), 4.8, true, true, "/images/rest-dosa.jpg"),

                new MenuItem("item-gb-1", r4.getId(), "Avocado Quinoa Harvest Bowl",
                        "Roasted chickpeas, avocado, herb quinoa & lemon tahini drizzle",
                        "Healthy Bowls", new BigDecimal("319.00"), 4.7, true, true, "/images/rest-bowl.jpg"),
                new MenuItem("item-gb-2", r4.getId(), "Herb Grilled Chicken Salad",
                        "Tender grilled chicken breast over crisp greens & citrus vinaigrette",
                        "Healthy Bowls", new BigDecimal("359.00"), 4.6, false, true, "/images/rest-bowl.jpg")
        ));

        // Riders
        String r1Uid = UUID.randomUUID().toString();
        Rider rider1 = new Rider("rider-demo", "Vikram Rao", 2, r1Uid);
        rider1.setLatitude(12.9722);
        rider1.setLongitude(77.5952);
        rider1.setStatus(RiderStatus.ONLINE);
        rider1.setLastLocationAt(Instant.now());
        riderRepository.save(rider1);
        riderGeoStore.updateRiderLocation(rider1.getId(), 12.9722, 77.5952);
        userRepository.save(new User(r1Uid, "rider_demo", demoPass, Role.RIDER, rider1.getId()));

        String r2Uid = UUID.randomUUID().toString();
        Rider rider2 = new Rider("rider-demo-2", "Karan Verma", 2, r2Uid);
        rider2.setLatitude(12.9748);
        rider2.setLongitude(77.5920);
        rider2.setStatus(RiderStatus.ONLINE);
        rider2.setLastLocationAt(Instant.now());
        riderRepository.save(rider2);
        riderGeoStore.updateRiderLocation(rider2.getId(), 12.9748, 77.5920);
        userRepository.save(new User(r2Uid, "rider_demo2", demoPass, Role.RIDER, rider2.getId()));

        log.info("Seeded local demo catalog: 4 restaurants, 12 menu items, 2 online riders, and demo accounts.");
    }
}
