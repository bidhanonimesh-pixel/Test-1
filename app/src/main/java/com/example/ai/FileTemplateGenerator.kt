package com.example.ai

import com.example.data.FileFormat

object FileTemplateGenerator {

    fun templateFor(format: FileFormat, title: String = "OmniPersona Artifact"): String = when (format) {
        FileFormat.HTML -> """
            <!DOCTYPE html>
            <html lang="bn">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$title</title>
              <style>
                body { margin: 0; font-family: system-ui, sans-serif; background: radial-gradient(circle at top, #21104a, #06030f); color: #f5f3ff; display: grid; place-items: center; min-height: 100vh; }
                .card { max-width: 360px; padding: 24px; border-radius: 24px; background: rgba(25,17,50,0.85); border: 1px solid rgba(167,139,250,0.35); box-shadow: 0 18px 40px rgba(0,0,0,0.5); text-align: center; }
                .btn { display: inline-block; margin-top: 14px; padding: 10px 22px; border-radius: 999px; background: linear-gradient(90deg, #ff4fd8, #7c3aed, #22d3ee); color: #fff; text-decoration: none; font-weight: 700; }
              </style>
            </head>
            <body>
              <div class="card">
                <h2>$title</h2>
                <p>OmniPersona AI File Studio দিয়ে তৈরি লাইভ HTML প্রিভিউ কার্ড।</p>
                <a class="btn" href="#">শুরু করুন</a>
              </div>
            </body>
            </html>
        """.trimIndent()

        FileFormat.SVG -> """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 260" width="400" height="260">
              <defs>
                <radialGradient id="bg" cx="50%" cy="45%" r="65%">
                  <stop offset="0%" stop-color="#281154" />
                  <stop offset="100%" stop-color="#05030d" />
                </radialGradient>
                <linearGradient id="ring" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stop-color="#ff4fd8" />
                  <stop offset="50%" stop-color="#8b5cf6" />
                  <stop offset="100%" stop-color="#22d3ee" />
                </linearGradient>
              </defs>
              <rect width="400" height="260" rx="28" fill="url(#bg)" />
              <circle cx="200" cy="126" r="68" fill="none" stroke="url(#ring)" stroke-width="10" />
              <circle cx="200" cy="126" r="46" fill="#120826" stroke="#a78bfa" stroke-opacity="0.4" stroke-width="2" />
              <path d="M200 94 L209 117 L232 126 L209 135 L200 158 L191 135 L168 126 L191 117 Z" fill="url(#ring)" />
              <text x="200" y="228" text-anchor="middle" fill="#e9d5ff" font-family="sans-serif" font-size="16" font-weight="600">$title</text>
            </svg>
        """.trimIndent()

        FileFormat.DOC -> """
            <html><body style="font-family: Arial, sans-serif; color:#1e1b4b; padding:24px;">
            <h1 style="color:#6d28d9;">$title</h1>
            <p><strong>Prepared by:</strong> OmniPersona AI Companion</p>
            <hr />
            <h3>Executive Summary</h3>
            <p>এই ডকুমেন্টটি সরাসরি OmniPersona File Studio থেকে তৈরি ও প্রিভিউ করা হয়েছে।</p>
            <ul>
              <li>Voice-first hands-free workflow</li>
              <li>Real-time emotional companion memory</li>
              <li>Cross-app accessibility automation</li>
            </ul>
            </body></html>
        """.trimIndent()

        FileFormat.APEX -> """
            public with sharing class OmniPersonaController {
                @AuraEnabled(cacheable=true)
                public static List<Account> getRecentAccounts() {
                    return [
                        SELECT Id, Name, Industry, AnnualRevenue
                        FROM Account
                        ORDER BY CreatedDate DESC
                        LIMIT 20
                    ];
                }

                @AuraEnabled
                public static Id createFollowUpTask(Id accountId, String subject) {
                    Task t = new Task(
                        WhatId = accountId,
                        Subject = String.isBlank(subject) ? 'OmniPersona Follow-Up' : subject,
                        Status = 'Not Started',
                        Priority = 'High',
                        ActivityDate = Date.today().addDays(2)
                    );
                    insert t;
                    return t.Id;
                }
            }
        """.trimIndent()

        FileFormat.TXT -> """
            $title
            ==========================
            আজকের নোট ও গুরুত্বপূর্ণ কাজ:
            ১. সকালের প্ল্যান রিভিউ করা
            ২. জরুরি মেসেজের উত্তর দেওয়া
            ৩. রাতে সময়মতো বিশ্রাম নেওয়া
        """.trimIndent()

        FileFormat.MD -> """
            # $title

            > Generated inside **OmniPersona AI File Studio**

            ## Key Goals
            - [x] Continuous hands-free live voice loop
            - [x] 8 immersive human personas & dynamic moods
            - [ ] Configure ElevenLabs human voice key in Settings

            ```kotlin
            val status = "OmniPersona Ready"
            ```
        """.trimIndent()

        FileFormat.JSON -> """
            {
              "app": "OmniPersona AI",
              "artifact": "$title",
              "persona": "girlfriend",
              "mood": "💗 রোমান্টিক ও উষ্ণ",
              "voiceEngine": "android_tts",
              "features": ["hands_free_voice", "floating_orb", "accessibility", "self_evolve"]
            }
        """.trimIndent()

        FileFormat.CSV -> """
            Step,Agent,Action,Status
            1,Planner Agent,Decompose user goal,DONE
            2,Vision Agent,Check active screen context,READY
            3,Builder Agent,Generate artifact template,DONE
            4,OS Control Agent,Dispatch permitted action,PENDING
            5,QA Safety Agent,Verify confirmation gate,READY
        """.trimIndent()
    }
}
