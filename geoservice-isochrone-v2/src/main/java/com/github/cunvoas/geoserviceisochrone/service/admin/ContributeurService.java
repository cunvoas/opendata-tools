package com.github.cunvoas.geoserviceisochrone.service.admin;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.github.cunvoas.geoserviceisochrone.exception.ExceptionAdmin;
import com.github.cunvoas.geoserviceisochrone.extern.helper.EmailSender;
import com.github.cunvoas.geoserviceisochrone.model.admin.Association;
import com.github.cunvoas.geoserviceisochrone.model.admin.Contributeur;
import com.github.cunvoas.geoserviceisochrone.model.admin.ContributeurRole;
import com.github.cunvoas.geoserviceisochrone.repo.admin.ContributeurRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Business Service impl.
 */
@Service
@Slf4j
public class ContributeurService {
	
	@Autowired
	private ContributeurRepository contributeurRepository;
	@Autowired
	private PasswordService passwordService;

	@Autowired
	private EmailSender emailSender;

	@Autowired(required = false)
	private SessionRegistry sessionRegistry;

	/**
	 * Expire toutes les sessions HTTP actives du contributeur ciblé.
	 * @param contributorId identifiant du contributeur
	 */
	private void expireUserSessions(Long contributorId) {
		if (sessionRegistry == null || contributorId == null) {
			return;
		}
		for (Object principal : sessionRegistry.getAllPrincipals()) {
			if (principal instanceof Contributeur c && contributorId.equals(c.getId())) {
				for (SessionInformation info : sessionRegistry.getAllSessions(principal, false)) {
					info.expireNow();
				}
			}
		}
	}
	
	/**
	 * findAll.
	 * @return list Contributeur
	 */
	public List<Contributeur> findAll() {
		return contributeurRepository.findAll();
	}
	
	/**
	 * findByAssociation.
	 * @param asso Association
	 * @return list Contributeur
	 */
	public List<Contributeur> findByAssociation(Association asso) {
		if (asso!=null) {
			return contributeurRepository.findByAssociation(asso);
		} else {
			return new ArrayList<>(0);
		}
	}
	
	
	
	/**
	 * get Contributeur.
	 * @param id Contributeur
	 * @return Contributeur
	 */
	public Contributeur get(Long id) {
		Optional<Contributeur> oUser = contributeurRepository.findById(id);
		if (oUser.isPresent()) {
			return oUser.get();
		}
		return null;
	}
	

	/**
	 * getByEmail.
	 * @param email Contributeur email
	 * @return Contributeur
	 */
	public Contributeur getByEmail(String email) {
		Optional<Contributeur> oUser = contributeurRepository.findByEmail(email);
		if (oUser.isPresent()) {
			return oUser.get();
		}
		return null;
	}


	/**
	 * getByLogin.
	 * @param login Contributeur
	 * @return Contributeur
	 */
	public Optional<Contributeur>  getByLogin(String login) {
		Optional<Contributeur> oUser = contributeurRepository.findByLogin(login);
//		if (oUser.isPresent()) {
//			return oUser.get();
//		}
		return oUser;
	}
	
	/**
	 * delete Contributeur by id.
	 * @param id Contributeur
	 */
	public void delete(Long id) {
		contributeurRepository.deleteById(id);
		expireUserSessions(id);
	}

	/**
	 * Met à jour la date de dernière connexion du contributeur.
	 * @param contributeur contributeur connecté
	 */
	public void updateLoginDate(Contributeur contributeur) {
		contributeur.setLastLoginDate(new Date());
		contributeurRepository.save(contributeur);
	}
	
	/**
	 * save.
	 * @param contributeur Contributeur
	 * @param pwdGenNeeded need password generation ?
	 * @return Contributeur
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Contributeur save(Contributeur contributeur, boolean pwdGenNeeded) {
		boolean newAccount=false;
		boolean newPassword=false;
		boolean roleChanged=false;
		String myPassword="";
		
		Contributeur toBeSaved = null;
		Optional<Contributeur> oUser = Optional.empty();
		if (contributeur.getId()!=null) {
			oUser = contributeurRepository.findById(contributeur.getId());
		}
		
		if (oUser!=null && oUser.isPresent()) {
			toBeSaved = oUser.get();
			
			// change the password here
			if (StringUtils.isNotEmpty(contributeur.getPassword())) {
				
				if (!passwordService.isSafe(contributeur.getPassword())) {
					throw new ExceptionAdmin(ExceptionAdmin.RG_PWD_NOT_SAFE);
				}
				
				toBeSaved.setPassword(
						passwordService.securizePassword(contributeur.getPassword())
					);
				
				// load for email info
				Contributeur contribConnected =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
				if (!contribConnected.getId().equals(toBeSaved.getId())) {
					newPassword=true;
					myPassword = contributeur.getPassword();
				}
			}
			
		} else {
			newAccount=true;
			
			toBeSaved = contributeur;
			if (contributeurRepository.existsByEmail(toBeSaved.getEmail())) {
				throw new ExceptionAdmin(ExceptionAdmin.RG_EMAIL_EXISTS);
			}
			if (contributeurRepository.existsByLogin(toBeSaved.getLogin())) {
				throw new ExceptionAdmin(ExceptionAdmin.RG_LOGIN_EXISTS);
			}

			// force clean ID to ensure new one
			toBeSaved.setId(null);
			toBeSaved.setCreationDate(new Date());
			
			// change the password here
			if (StringUtils.isNotEmpty(contributeur.getPassword())) {
				
				if (!passwordService.isSafe(contributeur.getPassword())) {
					throw new ExceptionAdmin(ExceptionAdmin.RG_PWD_NOT_SAFE);
				}
				newPassword=true;
				// clone the password
				myPassword = String.valueOf(contributeur.getPassword());
				toBeSaved.setPassword(
						passwordService.securizePassword(contributeur.getPassword())
					);
			} else {
				pwdGenNeeded=true;
			}
		}
		
		if (pwdGenNeeded) {
			newPassword=true;
			String newPass = passwordService.generatePassword(20);
			myPassword = newPass;
			toBeSaved.setPassword(
					passwordService.securizePassword(newPass)
				);
		}
		
		
		toBeSaved.setUpdateDate(new Date());
		toBeSaved.setNom(contributeur.getNom());
		toBeSaved.setPrenom(contributeur.getPrenom());
		toBeSaved.setLogin(contributeur.getLogin());
		ContributeurRole newRole = contributeur.getRole() != null
				? contributeur.getRole()
				: ContributeurRole.ASSOCIATION_CONSTRIBUTOR;
		if (!newAccount && toBeSaved.getRole() != null && !toBeSaved.getRole().equals(newRole)) {
			roleChanged = true;
		}
		toBeSaved.setRole(newRole);
		toBeSaved.setEmail(contributeur.getEmail());
		toBeSaved.setAssociation(contributeur.getAssociation());
		
		toBeSaved.setIdRegion(contributeur.getIdRegion());
		toBeSaved.setIdCommunauteCommune(contributeur.getIdCommunauteCommune());
		toBeSaved.setIdCommune(contributeur.getIdCommune());
		
		toBeSaved = contributeurRepository.save(toBeSaved);
		if (!newAccount && (roleChanged || newPassword)) {
			expireUserSessions(toBeSaved.getId());
		}
		
		if (newAccount) {
			emailSender.sendWelcome(toBeSaved.getEmail(), toBeSaved.getFullName(), toBeSaved.getLogin());
		}
		
		if (newPassword) {
			log.error("send email with password");
			
			Contributeur contribConnected =  (Contributeur)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
			if (!contribConnected.getLogin().equals(toBeSaved.getLogin())) {
				emailSender.sendPassword(toBeSaved.getEmail(), toBeSaved.getFullName(), myPassword, toBeSaved.getLogin());
				
			} else {
				emailSender.sendPassword(toBeSaved.getEmail(), toBeSaved.getFullName(), myPassword);
				
			}
		}
		myPassword=null;
		
		// IMPORTANT clear password on memory
		// fails with open-in-view
		// //toBeSaved.setPassword(null);
		return toBeSaved;
	}

}
