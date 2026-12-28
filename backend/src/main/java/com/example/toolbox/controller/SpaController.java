package com.example.toolbox.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {

    @GetMapping({"/tool/{code}", "/category/{code}", "/voice", "/games", "/games/{code}", "/arcade"})
    public String forwardToSpa() {
        return "forward:/index.html";
    }
}
