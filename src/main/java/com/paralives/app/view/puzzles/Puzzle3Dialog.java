package com.paralives.app.view.puzzles;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JTextField;
import java.awt.FlowLayout;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 3: "The Codebreaker".
 */
public class Puzzle3Dialog extends JDialog {
    public static final int SECRET_CODE = 537;
    private final Runnable onSolved;
    private final JTextField text;

    public Puzzle3Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 03 - The Codebreaker", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");

        setResizable(false);
        setSize(860, 560);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        setLayout(new FlowLayout());

        text = new JTextField(20);
        add(text);

        JButton btnSubmit = new JButton("Submit");
        add(btnSubmit);

        btnSubmit.addActionListener(e -> attemptSubmit(text.getText()));

    }
    public void attemptSubmit(String ans){
        String clean = ans.trim();
        if(clean.length() == 3){
            if(clean.equals("972")){
                onSolved.run();
                dispose();
            }   
        }

    }

}
