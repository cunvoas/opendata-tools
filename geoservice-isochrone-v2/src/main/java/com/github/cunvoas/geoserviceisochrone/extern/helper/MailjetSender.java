package com.github.cunvoas.geoserviceisochrone.extern.helper;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.model.tools.EmailToContributor;
import com.mailjet.client.ClientOptions;
import com.mailjet.client.MailjetClient;
import com.mailjet.client.errors.MailjetException;
import com.mailjet.client.transactional.Attachment;
import com.mailjet.client.transactional.SendContact;
import com.mailjet.client.transactional.SendEmailsRequest;
import com.mailjet.client.transactional.TrackClicks;
import com.mailjet.client.transactional.TrackOpens;
import com.mailjet.client.transactional.TransactionalEmail;
import com.mailjet.client.transactional.response.SendEmailsResponse;

import okhttp3.OkHttpClient;


/**
 * Composant utilitaire pour l'envoi d'e-mails via l'API Mailjet.
 * Permet de construire et d'envoyer des e-mails transactionnels avec ou sans pièce jointe.
 * @author cunvoas
 * @see https://github.com/mailjet/mailjet-apiv3-java
 * @see https://dev.mailjet.com/email/guides/send-api-v31/
 */
@Component
public class MailjetSender {

	@Autowired
	private ApplicationBusinessProperties applicationBusinessProperties;

	private final OkHttpClient okHttpClient = new OkHttpClient.Builder()
			.connectTimeout(60, TimeUnit.SECONDS)
			.readTimeout(60, TimeUnit.SECONDS)
			.writeTimeout(60, TimeUnit.SECONDS)
			.build();
	
	/**
	 * Envoie un e-mail à l'aide de Mailjet.
	 * @param mailToContrib objet EmailToContributor contenant les informations du mail
	 * @return l'objet EmailToContributor mis à jour avec le statut d'envoi
	 * @throws MailjetException en cas d'erreur Mailjet
	 * @throws IOException en cas d'erreur d'accès aux fichiers
	 */
	public EmailToContributor send(EmailToContributor mailToContrib) throws MailjetException, IOException {
        
		 ClientOptions options = ClientOptions.builder()
				.apiKey(applicationBusinessProperties.getMailjetToken())
				.apiSecretKey(applicationBusinessProperties.getMailjetSecret())
				.okHttpClient(okHttpClient)
                .build();

        MailjetClient client = new MailjetClient(options);
	    
        
        Attachment logo = Attachment.fromFile(mailToContrib.getLogoAutmel());
        logo.setContentID("logo");
        
        TransactionalEmail message1 = TransactionalEmail
                .builder()
                .from(new SendContact(applicationBusinessProperties.getMailjetSenderEmail(), applicationBusinessProperties.getMailjetSenderName()))
                .to(new SendContact(mailToContrib.getEmail(), mailToContrib.getName()))
                .subject(mailToContrib.getSubject())
                .htmlPart(mailToContrib.getMessage())
                // never track our supporters
                .trackOpens(TrackOpens.DISABLED)
                .trackClicks(TrackClicks.DISABLED)
                .inlinedAttachment(logo)
//                .attachment(Attachment.fromFile(mailToContrib.getLogoAutmel()))
//                .header("test-header-key", "test-value")
//                .customID("custom-id-value")
                .build();

        SendEmailsRequest request = SendEmailsRequest
                .builder()
                .message(message1) // you can add up to 50 messages per request
                .build();

        // act
        SendEmailsResponse response = request.sendWith(client);
        mailToContrib.setStatus(response.getMessages()[0].getStatus().name());
        
        return mailToContrib;
	}
	
}