package com.example.usermanagement.service;

import com.example.usermanagement.entities.User;

public interface IUserService {
    User registerUser(User user) throws Exception;
    String login(String username, String password) throws Exception;
}

