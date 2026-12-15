package com.example.Keuangan.security;

import com.example.Keuangan.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {

	public User getUser() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !auth.isAuthenticated() || auth.getPrincipal().equals("anonymousUser")) {
			return null;
		}
		return (User) auth.getPrincipal();
	}

	public Long getUserId() {
		User user = getUser();
		return user != null ? user.getId() : null;
	}

	public boolean isAuthenticated() {
		return getUser() != null;
	}
}