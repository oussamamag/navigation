package com.navigation.common.demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a rich, realistic demo dataset covering every module and every state/flow, so the whole
 * platform can be explored without any manual data entry:
 *
 * <ul>
 *   <li><b>Agents &amp; certifications</b> — across services, with certifications in every
 *       {@code ExpiryStatus} (valid / expiring-soon / expired / none) to drive the expiry badges,
 *       the certifications overview, and the alert generator.</li>
 *   <li><b>Documents</b> — one per category, some with multiple versions + tags + access log
 *       (metadata only: seeded versions have no backing file, so download is a no-op — real
 *       uploads still work).</li>
 *   <li><b>Chat</b> — GROUP / SERVICE / DIRECT rooms with members and messages (some pinned).</li>
 *   <li><b>Bureau de piste</b> — apron-log entries across every category and severity.</li>
 *   <li><b>Flights</b> — extra flights covering every {@code FlightStatus}, spread over time for
 *       meaningful statistics, with flight events for the detail timeline.</li>
 *   <li><b>Alerts</b> — delayed/cancelled flights, expiring/expired certs and apron incidents feed
 *       the generator (OPEN alerts); a couple of ACKNOWLEDGED alerts populate the "Traitées" tab.</li>
 * </ul>
 *
 * <p>Idempotent and ordering-safe: it runs once (guarded on an empty {@code agents} table) and
 * after {@link com.navigation.identity.DataInitializer} so chat rooms can reference seeded users.
 *
 * <p><b>Demo/dev data — do not enable against a real environment.</b>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "navigation.seed", name = "enabled", havingValue = "true")
@Order(2)
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

  private final JdbcTemplate jdbc;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    Integer existing = jdbc.queryForObject("SELECT count(*) FROM agents", Integer.class);
    if (existing != null && existing > 0) {
      return; // already seeded on a previous boot
    }
    log.info("Seeding comprehensive demo dataset (agents, docs, chat, apron, flights, alerts)…");
    seedSiteAssignments();
    seedAgentsAndCertifications();
    seedDocuments();
    seedDistributions();
    seedChat();
    seedApronLog();
    seedFlights();
    seedAcknowledgedAlerts();
    log.info("Demo dataset seeded.");
  }

  // ---------------------------------------------------------------------------------------------
  // Multi-site supervision — spread the pre-seeded services across the seeded sites so the
  // supervision roll-up shows several populated sites (migration 0017 backfilled them all to ALG).
  // ---------------------------------------------------------------------------------------------
  private void seedSiteAssignments() {
    jdbc.update(
        """
        UPDATE services SET site_id = (SELECT id FROM sites s WHERE s.code = v.site)
        FROM (VALUES
          ('BDP','ORN'),
          ('AIS','ORN'),
          ('RH', 'OGX'),
          ('QS', 'OGX')
        ) AS v(svc, site)
        WHERE services.code = v.svc;
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // Agents + certifications (every ExpiryStatus is represented)
  // ---------------------------------------------------------------------------------------------
  private void seedAgentsAndCertifications() {
    jdbc.update(
        """
        INSERT INTO agents (id, version, created_at, created_by, matricule, first_name, last_name,
                            job_function, grade, email, active, service_id)
        SELECT gen_random_uuid(), 0, now(), 'seed', v.mat, v.fn, v.ln, v.jf, v.gr, v.em, v.active,
               (SELECT id FROM services s WHERE s.code = v.svc)
        FROM (VALUES
          ('AG001','Karim','Bensalah','Chef de tour',            'Contrôleur principal',   'k.bensalah@navigation.local',   true,  'TWR'),
          ('AG002','Sarah','Mansouri','Controleur tour',         'Contrôleur confirmé',    's.mansouri@navigation.local',   true,  'TWR'),
          ('AG003','Yacine','Boudiaf','Controleur approche',     'Contrôleur confirmé',    'y.boudiaf@navigation.local',    true,  'APP'),
          ('AG004','Amine','Haddad','Controleur radar',          'Contrôleur confirmé',    'a.haddad@navigation.local',     true,  'APP'),
          ('AG005','Leila','Cherif','Controleur en route',       'Contrôleur confirmé',    'l.cherif@navigation.local',     true,  'ACC'),
          ('AG006','Omar','Ziani','Agent bureau de piste',       'Agent principal',        'o.ziani@navigation.local',      true,  'BDP'),
          ('AG007','Nadia','Belkacem','Agent information aero',   'Agent principal',       'n.belkacem@navigation.local',   true,  'AIS'),
          ('AG008','Sofiane','Ait Ali','Responsable formation',   'Cadre supérieur',       's.aitali@navigation.local',    true,  'RH'),
          ('AG009','Rachid','Toumi','Auditeur qualite',          'Cadre supérieur',        'r.toumi@navigation.local',      true,  'QS'),
          ('AG010','Farida','Slimani','Controleur (inactif)',    'Contrôleur stagiaire',   'f.slimani@navigation.local',    false, 'TWR')
        ) AS v(mat, fn, ln, jf, gr, em, active, svc);
        """);

    // reference = free text, issue_date/expiry_date drive ExpiryStatus (warning window = 30 days).
    jdbc.update(
        """
        INSERT INTO certifications (id, version, created_at, created_by, agent_id, type_id,
                                    reference, issue_date, expiry_date, notes)
        SELECT gen_random_uuid(), 0, now(), 'seed',
               (SELECT id FROM agents a WHERE a.matricule = v.mat),
               (SELECT id FROM certification_types t WHERE t.code = v.ctype),
               v.ref, v.issue, v.expiry, v.notes
        FROM (VALUES
          -- agent, type, reference, issue_date, expiry_date, notes
          ('AG001','LICENCE',     'LIC-ATC-1042', (CURRENT_DATE - INTERVAL '6 years')::date,  NULL::date,                                'Licence de base'),
          ('AG001','MEDICAL',     'MED-2025-118', (CURRENT_DATE - INTERVAL '11 months')::date,(CURRENT_DATE + INTERVAL '18 days')::date, 'Visite annuelle a renouveler'),
          ('AG001','TWR_RATING',  'TWR-LFxx-7',   (CURRENT_DATE - INTERVAL '8 months')::date, (CURRENT_DATE + INTERVAL '400 days')::date, NULL),
          ('AG002','TWR_RATING',  'TWR-LFxx-11',  (CURRENT_DATE - INTERVAL '11 months')::date,(CURRENT_DATE + INTERVAL '9 days')::date,  'Habilitation tour'),
          ('AG002','ENGLISH',     'ELP-4',        (CURRENT_DATE - INTERVAL '1 year')::date,   (CURRENT_DATE + INTERVAL '600 days')::date, 'Niveau OACI 4'),
          ('AG002','MEDICAL',     'MED-2025-203', (CURRENT_DATE - INTERVAL '3 months')::date, (CURRENT_DATE + INTERVAL '270 days')::date, NULL),
          ('AG003','RADAR_RATING','RAD-APP-3',    (CURRENT_DATE - INTERVAL '14 months')::date,(CURRENT_DATE - INTERVAL '15 days')::date, 'Habilitation radar expiree'),
          ('AG003','MEDICAL',     'MED-2025-090', (CURRENT_DATE - INTERVAL '6 months')::date, (CURRENT_DATE + INTERVAL '180 days')::date, NULL),
          ('AG003','LICENCE',     'LIC-ATC-1071', (CURRENT_DATE - INTERVAL '5 years')::date,  NULL::date,                                NULL),
          ('AG004','RADAR_RATING','RAD-APP-8',    (CURRENT_DATE - INTERVAL '2 months')::date, (CURRENT_DATE + INTERVAL '300 days')::date, NULL),
          ('AG004','SAFETY',      'SAF-2024-55',  (CURRENT_DATE - INTERVAL '26 months')::date,(CURRENT_DATE - INTERVAL '40 days')::date, 'Formation securite a recycler'),
          ('AG004','ENGLISH',     'ELP-5',        (CURRENT_DATE - INTERVAL '2 years')::date,  (CURRENT_DATE + INTERVAL '24 days')::date, 'Renouvellement proche'),
          ('AG005','LICENCE',     'LIC-ATC-1099', (CURRENT_DATE - INTERVAL '4 years')::date,  NULL::date,                                NULL),
          ('AG005','RECURRENT',   'REC-2025-12',  (CURRENT_DATE - INTERVAL '11 months')::date,(CURRENT_DATE + INTERVAL '4 days')::date,  'Recyclage imminent'),
          ('AG005','MEDICAL',     'MED-2025-140', (CURRENT_DATE - INTERVAL '1 month')::date,  (CURRENT_DATE + INTERVAL '330 days')::date, NULL),
          ('AG006','SAFETY',      'SAF-2025-70',  (CURRENT_DATE - INTERVAL '4 months')::date, (CURRENT_DATE + INTERVAL '500 days')::date, NULL),
          ('AG006','MEDICAL',     'MED-2024-311', (CURRENT_DATE - INTERVAL '13 months')::date,(CURRENT_DATE - INTERVAL '5 days')::date,  'Aptitude expiree'),
          ('AG007','ENGLISH',     'ELP-6',        (CURRENT_DATE - INTERVAL '1 year')::date,   (CURRENT_DATE + INTERVAL '700 days')::date, NULL),
          ('AG007','QUALIF',      'QUAL-AIS-2',   (CURRENT_DATE - INTERVAL '3 years')::date,  NULL::date,                                'Qualification AIS'),
          ('AG008','SAFETY',      'SAF-2025-81',  (CURRENT_DATE - INTERVAL '8 months')::date, (CURRENT_DATE + INTERVAL '120 days')::date, NULL),
          ('AG008','RECURRENT',   'REC-2025-19',  (CURRENT_DATE - INTERVAL '11 months')::date,(CURRENT_DATE + INTERVAL '27 days')::date, 'A planifier'),
          ('AG009','LICENCE',     'LIC-QS-4',     (CURRENT_DATE - INTERVAL '7 years')::date,  NULL::date,                                NULL),
          ('AG009','SAFETY',      'SAF-2025-05',  (CURRENT_DATE - INTERVAL '5 months')::date, (CURRENT_DATE + INTERVAL '210 days')::date, NULL),
          ('AG010','MEDICAL',     'MED-2024-002', (CURRENT_DATE - INTERVAL '16 months')::date,(CURRENT_DATE - INTERVAL '120 days')::date,'Agent inactif'),
          ('AG010','TWR_RATING',  'TWR-LFxx-2',   (CURRENT_DATE - INTERVAL '20 months')::date,(CURRENT_DATE - INTERVAL '90 days')::date, NULL)
        ) AS v(mat, ctype, ref, issue, expiry, notes);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // Documents (+ versions, tags, access log) — one per category, some multi-version
  // ---------------------------------------------------------------------------------------------
  private void seedDocuments() {
    jdbc.update(
        """
        INSERT INTO documents (id, version, created_at, created_by, title, description, category_id)
        SELECT gen_random_uuid(), 0, now() - v.age, 'ais', v.title, v.descr,
               (SELECT id FROM document_categories c WHERE c.code = v.cat)
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',            'Carte et consignes aerodrome Paris-CDG',          'AIP',          INTERVAL '40 days'),
          ('SUP 045/26 - Travaux piste 09/27',     'Supplement AIP - fermeture partielle de piste',   'SUP',          INTERVAL '12 days'),
          ('AIC A 03/26 - Procedures RNAV',        'Nouvelles procedures de navigation de surface',   'AIC',          INTERVAL '25 days'),
          ('Procedure Tour - Basse visibilite',    'LVP - operations par visibilite reduite',         'PROCEDURE',    INTERVAL '90 days'),
          ('Note de service 12/26 - Roulements',   'Organisation des roulements equipes',             'NOTE_SERVICE', INTERVAL '6 days'),
          ('Circulaire - Surete aeroportuaire',    'Consignes de surete et controle acces',           'CIRCULAIRE',   INTERVAL '18 days'),
          ('Manuel qualite SMS - Edition 4',       'Systeme de gestion de la securite',               'QUALITE',      INTERVAL '200 days')
        ) AS v(title, descr, cat, age);
        """);

    jdbc.update(
        """
        INSERT INTO document_tags (document_id, tag)
        SELECT (SELECT id FROM documents d WHERE d.title = v.title), v.tag
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',         'aerodrome'),
          ('AIP AD 2 LFPG - Aerodrome',         'lfpg'),
          ('AIC A 03/26 - Procedures RNAV',     'rnav'),
          ('AIC A 03/26 - Procedures RNAV',     'navigation'),
          ('Procedure Tour - Basse visibilite', 'lvp'),
          ('Procedure Tour - Basse visibilite', 'securite'),
          ('Manuel qualite SMS - Edition 4',    'sms'),
          ('Manuel qualite SMS - Edition 4',    'qualite')
        ) AS v(title, tag);
        """);

    // Versions: most documents have 1; two have a small history. storage_key has no backing file.
    jdbc.update(
        """
        INSERT INTO document_versions (id, version, created_at, created_by, document_id,
                                       version_number, file_name, content_type, size_bytes,
                                       storage_key, note)
        SELECT gen_random_uuid(), 0, now() - v.age, v.author,
               (SELECT id FROM documents d WHERE d.title = v.title),
               v.vnum, v.fname, 'application/pdf', v.size, v.skey, v.note
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',            1, 'aip-ad2-lfpg-v1.pdf',   'ais', 482113,  'seed-aip-lfpg-1', 'Version initiale',        INTERVAL '40 days'),
          ('AIP AD 2 LFPG - Aerodrome',            2, 'aip-ad2-lfpg-v2.pdf',   'ais', 496540,  'seed-aip-lfpg-2', 'Mise a jour balisage',    INTERVAL '9 days'),
          ('SUP 045/26 - Travaux piste 09/27',     1, 'sup-045-26.pdf',        'ais', 210338,  'seed-sup-045',    NULL,                      INTERVAL '12 days'),
          ('AIC A 03/26 - Procedures RNAV',        1, 'aic-a-03-26.pdf',       'ais', 355201,  'seed-aic-03',     NULL,                      INTERVAL '25 days'),
          ('Procedure Tour - Basse visibilite',    1, 'proc-lvp-v1.pdf',       'ais', 128744,  'seed-lvp-1',      'Redaction initiale',      INTERVAL '90 days'),
          ('Procedure Tour - Basse visibilite',    2, 'proc-lvp-v2.pdf',       'ais', 131980,  'seed-lvp-2',      'Revue annuelle',          INTERVAL '45 days'),
          ('Procedure Tour - Basse visibilite',    3, 'proc-lvp-v3.pdf',       'ais', 134002,  'seed-lvp-3',      'Ajout seuils RVR',        INTERVAL '5 days'),
          ('Note de service 12/26 - Roulements',   1, 'ns-12-26.pdf',          'rh',  64211,   'seed-ns-12',      NULL,                      INTERVAL '6 days'),
          ('Circulaire - Surete aeroportuaire',    1, 'circ-surete.pdf',       'ais', 98330,   'seed-circ-1',     NULL,                      INTERVAL '18 days'),
          ('Manuel qualite SMS - Edition 4',       1, 'sms-ed4-v1.pdf',        'qualite', 1204880, 'seed-sms-1',  'Edition 4',               INTERVAL '200 days'),
          ('Manuel qualite SMS - Edition 4',       2, 'sms-ed4-v2.pdf',        'qualite', 1210544, 'seed-sms-2',  'Amendement 4.1',          INTERVAL '30 days')
        ) AS v(title, vnum, fname, author, size, skey, note, age);
        """);

    jdbc.update(
        """
        INSERT INTO document_access_log (id, version, created_at, created_by, document_id,
                                         version_number, username, action)
        SELECT gen_random_uuid(), 0, now() - v.age, v.username,
               (SELECT id FROM documents d WHERE d.title = v.title), v.vnum, v.username, v.action
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',         2, 'atc',   'VIEW',     INTERVAL '2 days'),
          ('AIP AD 2 LFPG - Aerodrome',         2, 'atc',   'DOWNLOAD', INTERVAL '2 days'),
          ('Procedure Tour - Basse visibilite', 3, 'superviseur', 'VIEW', INTERVAL '1 day'),
          ('Manuel qualite SMS - Edition 4',    2, 'qualite','DOWNLOAD', INTERVAL '4 hours')
        ) AS v(title, vnum, username, action, age);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // AIS distributions (+ a couple of read receipts) — populates /ais/inbox (SPEC §3.5). Without
  // this, every seeded document exists in the GED but nobody's inbox ever shows anything, since
  // the inbox only lists documents explicitly distributed to the caller's login/role/service.
  // ---------------------------------------------------------------------------------------------
  private void seedDistributions() {
    jdbc.update(
        """
        INSERT INTO document_distributions (id, version, created_at, created_by, document_id,
                                            target_type, target_ref, distributed_by,
                                            distributed_at, note)
        SELECT gen_random_uuid(), 0, now() - v.age, 'ais',
               (SELECT id FROM documents d WHERE d.title = v.title),
               v.ttype, v.tref, 'ais', now() - v.age, v.note
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',            'ROLE', 'ATC',         INTERVAL '9 days',  NULL),
          ('AIP AD 2 LFPG - Aerodrome',            'ROLE', 'SUPERVISEUR', INTERVAL '9 days',  NULL),
          ('SUP 045/26 - Travaux piste 09/27',     'ROLE', 'PISTE',       INTERVAL '12 days', 'A diffuser en briefing'),
          ('SUP 045/26 - Travaux piste 09/27',     'ROLE', 'ATC',         INTERVAL '12 days', NULL),
          ('AIC A 03/26 - Procedures RNAV',        'ROLE', 'ATC',         INTERVAL '25 days', NULL),
          ('Procedure Tour - Basse visibilite',    'ROLE', 'ATC',         INTERVAL '5 days',  NULL),
          ('Procedure Tour - Basse visibilite',    'ROLE', 'SUPERVISEUR', INTERVAL '5 days',  NULL),
          ('Circulaire - Surete aeroportuaire',    'ROLE', 'ADMIN',       INTERVAL '18 days', NULL),
          ('Circulaire - Surete aeroportuaire',    'ROLE', 'SUPERVISEUR', INTERVAL '18 days', NULL),
          ('Manuel qualite SMS - Edition 4',       'ROLE', 'QUALITE',     INTERVAL '30 days', 'Amendement 4.1'),
          ('Manuel qualite SMS - Edition 4',       'ROLE', 'ADMIN',       INTERVAL '30 days', NULL),
          ('Note de service 12/26 - Roulements',   'ROLE', 'RH_FORMATION',INTERVAL '6 days',  NULL),
          ('Note de service 12/26 - Roulements',   'USER', 'atc',         INTERVAL '6 days',  'Pour information directe')
        ) AS v(title, ttype, tref, age, note);
        """);

    // A few already-read receipts so the inbox shows a realistic mix of read/unread.
    jdbc.update(
        """
        INSERT INTO read_receipts (id, version, created_at, created_by, document_id, user_login, read_at)
        SELECT gen_random_uuid(), 0, now() - v.age, v.username,
               (SELECT id FROM documents d WHERE d.title = v.title), v.username, now() - v.age
        FROM (VALUES
          ('AIP AD 2 LFPG - Aerodrome',         'atc',   INTERVAL '2 days'),
          ('Procedure Tour - Basse visibilite', 'atc',   INTERVAL '1 day'),
          ('Manuel qualite SMS - Edition 4',    'admin', INTERVAL '4 hours')
        ) AS v(title, username, age);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // Chat rooms + members + messages
  // ---------------------------------------------------------------------------------------------
  private void seedChat() {
    jdbc.update(
        """
        INSERT INTO chat_rooms (id, version, created_at, created_by, name, type)
        SELECT gen_random_uuid(), 0, now() - v.age, 'admin', v.name, v.type
        FROM (VALUES
          ('Coordination TWR / Piste', 'GROUP',   INTERVAL '30 days'),
          ('Service AIS',              'SERVICE', INTERVAL '25 days'),
          ('Supervision',             'GROUP',   INTERVAL '20 days'),
          ('atc - piste',              'DIRECT',  INTERVAL '10 days')
        ) AS v(name, type, age);
        """);

    jdbc.update(
        """
        INSERT INTO chat_room_members (room_id, user_id)
        SELECT (SELECT id FROM chat_rooms r WHERE r.name = v.room),
               (SELECT id FROM users u WHERE u.username = v.username)
        FROM (VALUES
          ('Coordination TWR / Piste', 'admin'),
          ('Coordination TWR / Piste', 'atc'),
          ('Coordination TWR / Piste', 'piste'),
          ('Coordination TWR / Piste', 'superviseur'),
          ('Service AIS',              'admin'),
          ('Service AIS',              'ais'),
          ('Supervision',              'admin'),
          ('Supervision',              'superviseur'),
          ('Supervision',              'qualite'),
          ('atc - piste',              'atc'),
          ('atc - piste',              'piste')
        ) AS v(room, username)
        WHERE (SELECT id FROM users u WHERE u.username = v.username) IS NOT NULL;
        """);

    jdbc.update(
        """
        INSERT INTO messages (id, version, created_at, created_by, room_id, sender, content, pinned)
        SELECT gen_random_uuid(), 0, now() - v.age, v.sender,
               (SELECT id FROM chat_rooms r WHERE r.name = v.room), v.sender, v.content, v.pinned
        FROM (VALUES
          ('Coordination TWR / Piste', 'piste',       'Piste 09/27 fermee pour travaux jusqu''a 14h00 UTC.', true,  INTERVAL '5 hours'),
          ('Coordination TWR / Piste', 'atc',         'Bien recu, on bascule les departs sur 27L.',          false, INTERVAL '4 hours 50 minutes'),
          ('Coordination TWR / Piste', 'superviseur', 'Merci de tracer l''evenement au bureau de piste.',    false, INTERVAL '4 hours 40 minutes'),
          ('Service AIS',              'ais',         'Nouveau SUP 045/26 publie dans la GED.',              true,  INTERVAL '3 hours'),
          ('Service AIS',              'admin',       'Parfait, je notifie les equipes.',                    false, INTERVAL '2 hours 55 minutes'),
          ('Supervision',              'superviseur', 'Point securite hebdomadaire a 16h00.',                false, INTERVAL '2 hours'),
          ('Supervision',              'qualite',     'Je joins le dernier rapport SMS.',                    false, INTERVAL '110 minutes'),
          ('atc - piste',              'atc',         'Tu confirmes le repoussage du AF1234 ?',              false, INTERVAL '30 minutes'),
          ('atc - piste',              'piste',       'Confirme, repoussage en cours.',                      false, INTERVAL '25 minutes')
        ) AS v(room, sender, content, pinned, age);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // Bureau de piste — apron log across every category and severity
  // ---------------------------------------------------------------------------------------------
  private void seedApronLog() {
    jdbc.update(
        """
        INSERT INTO apron_log (id, version, created_at, created_by, category, severity, message, flight_number)
        SELECT gen_random_uuid(), 0, now() - v.age, v.author, v.category, v.severity, v.message, v.fn
        FROM (VALUES
          ('MOVEMENT',    'INFO',    'AF1234 au bloc, poste A12.',                         'AF1234', 'piste', INTERVAL '5 hours'),
          ('MOVEMENT',    'INFO',    'LH451 repousse du poste B04.',                        'LH451', 'piste', INTERVAL '4 hours 30 minutes'),
          ('COORDINATION','INFO',    'Coordination avitaillement TP440 avec l''assistance.','TP440', 'piste', INTERVAL '4 hours'),
          ('OBSERVATION', 'WARNING', 'FOD detecte pres du poste A10, balayage demande.',    NULL,    'piste', INTERVAL '3 hours 20 minutes'),
          ('MOVEMENT',    'INFO',    'BA306 arrive au poste C02.',                          'BA306', 'piste', INTERVAL '3 hours'),
          ('INCIDENT',    'WARNING', 'Choc passerelle sur poste A12, sans blesse.',         'AF1234','piste', INTERVAL '2 hours 40 minutes'),
          ('COORDINATION','INFO',    'Demande de tractage EK75 vers aire de degivrage.',    'EK75',  'piste', INTERVAL '2 hours'),
          ('OBSERVATION', 'INFO',    'Conditions meteo stables, vent 240/12kt.',            NULL,    'piste', INTERVAL '90 minutes'),
          ('INCIDENT',    'CRITICAL','Epandage hydrocarbures poste B04, pompiers alertes.',  'LH451', 'piste', INTERVAL '70 minutes'),
          ('MOVEMENT',    'INFO',    'AT785 en attente de poste, retard assistance.',       'AT785', 'piste', INTERVAL '45 minutes'),
          ('COORDINATION','INFO',    'Point de situation postes de nuit transmis.',          NULL,    'piste', INTERVAL '20 minutes'),
          ('OBSERVATION', 'WARNING', 'Balisage poste A08 partiellement hors service.',       NULL,    'piste', INTERVAL '8 minutes')
        ) AS v(category, severity, message, fn, author, age);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // Flights — extra flights covering every status + events for the timeline
  // ---------------------------------------------------------------------------------------------
  private void seedFlights() {
    jdbc.update(
        """
        INSERT INTO flights (id, version, created_at, created_by, flight_number, airline_id,
          aircraft_type_id, origin_id, destination_id, scheduled_departure, scheduled_arrival,
          actual_departure, actual_arrival, runway, status, remarks)
        SELECT gen_random_uuid(), 0, now(), 'seed', v.fn,
          (SELECT id FROM airlines a WHERE a.code = v.al),
          (SELECT id FROM aircraft_types t WHERE t.code = v.ac),
          (SELECT id FROM airports o WHERE o.code = v.orig),
          (SELECT id FROM airports d WHERE d.code = v.dest),
          now() + v.dep, now() + v.arr, v.adep, v.aarr, v.rwy, v.st, v.remarks
        FROM (VALUES
          -- completed (past) flights for statistics volume/spread
          ('AF9010','AFR','A320','LFPG','LPPT', INTERVAL '-3 days',      INTERVAL '-3 days' + INTERVAL '2 hours',  now() - INTERVAL '3 days',                     now() - INTERVAL '3 days' + INTERVAL '2 hours',  '27R','LANDED',    NULL),
          ('DL9020','DLH','A321','EDDF','EGLL', INTERVAL '-2 days',      INTERVAL '-2 days' + INTERVAL '2 hours',  now() - INTERVAL '2 days',                     now() - INTERVAL '2 days' + INTERVAL '2 hours',  '25L','LANDED',    NULL),
          ('BA9030','BAW','B738','EGLL','LFPG', INTERVAL '-1 day',       INTERVAL '-1 day'  + INTERVAL '90 minutes', now() - INTERVAL '1 day',                    now() - INTERVAL '1 day' + INTERVAL '95 minutes','09L','LANDED',    NULL),
          ('AF9100','AFR','CRJ9','LFPG','EDDF', INTERVAL '-26 hours',    INTERVAL '-26 hours' + INTERVAL '80 minutes', now() - INTERVAL '26 hours',               now() - INTERVAL '26 hours' + INTERVAL '80 minutes','27L','LANDED',  NULL),
          ('TP9120','TAP','A321','LPPT','LFPG', INTERVAL '-5 hours',     INTERVAL '-3 hours',                      now() - INTERVAL '5 hours' - INTERVAL '10 minutes', now() - INTERVAL '3 hours' + INTERVAL '5 minutes','08','LANDED', NULL),
          -- airborne now
          ('EK9040','UAE','B77W','OMDB','LFPG', INTERVAL '-6 hours',     INTERVAL '6 hours',                       now() - INTERVAL '6 hours',                    NULL,                                            NULL, 'EN_ROUTE',  NULL),
          ('AT9050','RAM','AT72','GMMN','LFPO', INTERVAL '-2 hours',     INTERVAL '30 minutes',                    now() - INTERVAL '2 hours',                    NULL,                                            '06','EN_ROUTE',  NULL),
          -- imminent / departing
          ('AF9060','AFR','A320','LFPG','EGLL', INTERVAL '40 minutes',   INTERVAL '2 hours',                       NULL, NULL, '27L','BOARDING',  NULL),
          ('DL9082','DLH','B738','EDDF','LFPO', INTERVAL '15 minutes',   INTERVAL '2 hours',                       now() - INTERVAL '2 minutes', NULL, '18','DEPARTED', NULL),
          -- future scheduled
          ('TP9070','TAP','A321','LPPT','LFPG', INTERVAL '3 hours',      INTERVAL '5 hours',                       NULL, NULL, NULL, 'SCHEDULED', NULL),
          ('EK9042','UAE','A332','OMDB','LFPG', INTERVAL '8 hours',      INTERVAL '15 hours',                      NULL, NULL, NULL, 'SCHEDULED', NULL),
          -- disrupted (feed the alert generator)
          ('DL9080','DLH','A332','EDDF','OMDB', INTERVAL '1 hour',       INTERVAL '7 hours',                       NULL, NULL, NULL, 'DELAYED',   'Retard de rotation amont'),
          ('AT9052','RAM','B738','GMMN','LFPO', INTERVAL '2 hours',      INTERVAL '5 hours',                       NULL, NULL, NULL, 'DELAYED',   'Attente creneau ATC'),
          ('BA9090','BAW','B738','EGLL','LFPO', INTERVAL '90 minutes',   INTERVAL '3 hours',                       NULL, NULL, NULL, 'CANCELLED', 'Annulation meteo (neige)')
        ) AS v(fn, al, ac, orig, dest, dep, arr, adep, aarr, rwy, st, remarks);
        """);

    jdbc.update(
        """
        INSERT INTO flight_events (id, version, created_at, created_by, flight_id, event_type,
                                   description, occurred_at, recorded_by)
        SELECT gen_random_uuid(), 0, now(), 'seed',
               (SELECT id FROM flights f WHERE f.flight_number = v.fn ORDER BY f.created_at DESC LIMIT 1),
               v.etype, v.descr, now() + v.at, v.by
        FROM (VALUES
          ('AF9010','STATUS',  'Embarquement termine',                 INTERVAL '-3 days' - INTERVAL '10 minutes', 'piste'),
          ('AF9010','STATUS',  'Decollage 27R',                        INTERVAL '-3 days',                          'atc'),
          ('AF9010','STATUS',  'Atterrissage a destination',           INTERVAL '-3 days' + INTERVAL '2 hours',     'atc'),
          ('EK9040','STATUS',  'Decollage OMDB, en route vers LFPG',   INTERVAL '-6 hours',                         'atc'),
          ('DL9080','DELAY',   'Retard notifie: rotation amont tardive', INTERVAL '-30 minutes',                    'piste'),
          ('DL9080','INFO',    'Nouveau creneau CTOT communique',      INTERVAL '-10 minutes',                      'superviseur'),
          ('BA9090','STATUS',  'Vol annule',                           INTERVAL '-20 minutes',                      'superviseur'),
          ('BA9090','INCIDENT','Chutes de neige, aeroport degrade',    INTERVAL '-25 minutes',                      'atc')
        ) AS v(fn, etype, descr, at, by);
        """);
  }

  // ---------------------------------------------------------------------------------------------
  // A couple of already-treated alerts so the "Traitées" tab is populated. OPEN alerts are
  // produced by the AlertGenerator from the seeded certs/flights/apron above.
  // ---------------------------------------------------------------------------------------------
  private void seedAcknowledgedAlerts() {
    jdbc.update(
        """
        INSERT INTO alerts (id, version, created_at, updated_at, created_by, type, severity, title,
                            message, source_ref, dedupe_key, status, acknowledged_by, acknowledged_at)
        SELECT gen_random_uuid(), 0, now() - v.age, now() - v.ackage, 'seed', v.type, v.sev, v.title,
               v.message, v.sref, v.dkey, 'ACKNOWLEDGED', v.ackby, now() - v.ackage
        FROM (VALUES
          ('FLIGHT_DELAYED','WARNING', 'Vol retarde traite - TP9120',
             'Le vol TP9120 a ete regularise apres coordination.', 'TP9120', 'SEED:flight:TP9120:delayed',
             'superviseur', INTERVAL '6 hours', INTERVAL '4 hours'),
          ('APRON_INCIDENT','CRITICAL','Incident aire traite - poste B04',
             'Epandage nettoye, poste remis en service.', 'apron', 'SEED:apron:b04:spill',
             'piste', INTERVAL '30 hours', INTERVAL '28 hours'),
          ('CERT_EXPIRING','INFO', 'Certification renouvelee - AG002',
             'Habilitation tour renouvelee, dossier a jour.', 'AG002', 'SEED:cert:AG002:twr',
             'rh', INTERVAL '3 days', INTERVAL '2 days')
        ) AS v(type, sev, title, message, sref, dkey, ackby, age, ackage);
        """);
  }
}
