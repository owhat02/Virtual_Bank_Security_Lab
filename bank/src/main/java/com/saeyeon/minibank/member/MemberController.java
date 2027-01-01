package com.saeyeon.minibank.member;

import com.saeyeon.minibank.account.AccountRepository;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class MemberController {
    private final MemberService memberService;
    private final MemberRepository members;
    private final AccountRepository accounts;

    public MemberController(MemberService memberService, MemberRepository members, AccountRepository accounts) {
        this.memberService = memberService;
        this.members = members;
        this.accounts = accounts;
    }

    @GetMapping("/")
    public String home(Authentication authentication, Model model) {
        model.addAttribute("member", members.findByLoginId(authentication.getName()).orElseThrow());
        model.addAttribute("accounts", accounts.findByMemberLoginIdOrderById(authentication.getName()));
        return "home";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/signup")
    public String signupForm(@ModelAttribute("form") SignupForm form) {
        return "signup";
    }

    @PostMapping("/signup")
    public String signUp(@Valid @ModelAttribute("form") SignupForm form, BindingResult errors) {
        if (errors.hasErrors()) return "signup";
        try {
            memberService.signUp(form.getLoginId(), form.getPassword(), form.getName());
        } catch (MemberService.DuplicateLoginIdException exception) {
            errors.rejectValue("loginId", "duplicate", "이미 사용 중인 아이디입니다.");
            return "signup";
        }
        return "redirect:/login?joined";
    }

    /** 상담원에게는 고객만 보여 준다. */
    @GetMapping("/counselor/customers")
    public String customers(Model model) {
        model.addAttribute("title", "고객 목록");
        model.addAttribute("members", members.findByRoleOrderById(Role.CUSTOMER));
        return "members";
    }

    @GetMapping("/admin/members")
    public String members(Model model) {
        model.addAttribute("title", "전체 회원");
        model.addAttribute("members", members.findAllByOrderById());
        return "members";
    }
}
