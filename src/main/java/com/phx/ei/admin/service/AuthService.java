package com.phx.ei.admin.service;

import com.phx.ei.admin.dto.LoginRequest;

public interface AuthService {
    String login(LoginRequest request);
}
