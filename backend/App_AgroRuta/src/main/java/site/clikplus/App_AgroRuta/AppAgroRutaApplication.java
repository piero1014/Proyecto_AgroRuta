package site.clikplus.App_AgroRuta;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AppAgroRutaApplication {

	public static void main(String[] args) {
		SpringApplication.run(AppAgroRutaApplication.class, args);
	}

}
