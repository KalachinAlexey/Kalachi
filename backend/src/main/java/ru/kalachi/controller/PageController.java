package ru.kalachi.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    @GetMapping({"/login", "/card", "/history", "/favorite", "/barista", "/barista/login",
        "/barista/queue", "/barista/menu", "/barista/customers"})
    String page() {
        return "forward:/index.html";
    }
}
