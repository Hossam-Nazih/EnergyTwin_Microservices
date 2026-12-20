package ma.emsi.energytwin.threshold;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class ThresholdServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ThresholdServiceApplication.class, args);
    }
}

