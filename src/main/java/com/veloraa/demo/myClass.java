package com.veloraa.demo;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class myClass {
    @GetMapping("abc")
    public String sayHello(){
        return "hello";
    }

}
