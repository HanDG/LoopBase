package com.loopbase.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.assistant.CompatibleTextOrganizer;
import com.loopbase.kernel.briefing.*;
import com.loopbase.kernel.memory.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class AiConfiguration {
    @Bean AiSettings aiSettings(Environment environment){return new AiSettings(environment);}
    @Bean TextOrganizer textOrganizer(AiSettings settings,ObjectMapper json){return new CompatibleTextOrganizer(settings,json);}
    @Bean SummarySource summarySource(BriefingService briefing,PatientService patients,JdbcTemplate db,ObjectMapper json,AiSettings settings){return new DatabaseSummarySource(briefing,patients,db,json,settings);}
}
