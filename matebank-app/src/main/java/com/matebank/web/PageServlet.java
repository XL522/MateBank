package com.matebank.web;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@WebServlet(urlPatterns = {"", "/photo", "/gif", "/meme", "/joke"})
public class PageServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String page = switch (request.getServletPath()) {
            case "/photo" -> "photo";
            case "/gif" -> "gif";
            case "/meme" -> "meme";
            case "/joke" -> "joke";
            default -> "home";
        };

        request.setAttribute("page", page);
        request.getRequestDispatcher("/WEB-INF/views/" + page + ".jsp").forward(request, response);
    }
}
