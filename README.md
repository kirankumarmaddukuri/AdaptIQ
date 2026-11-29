# AdaptIQ — AI-Powered Adaptive Competency Platform

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-brightgreen.svg?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19.2-blue.svg?logo=react&logoColor=white)](https://react.dev/)
[![MongoDB Atlas](https://img.shields.io/badge/MongoDB-Atlas%20Cloud-green.svg?logo=mongodb&logoColor=white)](https://www.mongodb.com/atlas)
[![Google Gemini](https://img.shields.io/badge/Google%20Gemini-Generative%20AI-orange.svg?logo=google&logoColor=white)](https://ai.google.dev/)
[![Vite](https://img.shields.io/badge/Vite-8.3-purple.svg?logo=vite&logoColor=white)](https://vitejs.dev/)
[![License](https://img.shields.io/badge/License-MIT-lightgrey.svg)](LICENSE)

> **AdaptIQ** is an enterprise-grade adaptive learning ecosystem that eliminates static, one-size-fits-all curricula. Powered by **Google Gemini AI**, **Spring Boot 3**, and **MongoDB Atlas**, AdaptIQ diagnoses an engineer's competency gaps through role-targeted diagnostic assessments and dynamically synthesizes personalized, level-aware learning roadmaps in real-time.

---

## 🌟 Key Features

### 🎯 10 Targeted Engineering Career Tracks
Pre-configured with industry-standard competency graphs, technical benchmarks, and evaluation criteria:
- **Full Stack Cloud Developer**
- **Frontend Architect**
- **Backend Engineer**
- **AI & Prompt Systems Engineer**
- **Java Developer**
- **DevOps Engineer**
- **Data Engineer**
- **QA Automation Engineer**
- **Security Engineer**
- **Product Engineer**

### 🧠 Adaptive AI Diagnostic Engine
- **Generative Diagnostic Quizzes**: Role-specific assessment questions generated dynamically via Google Gemini.
- **Competency Matrix Scoring**: Quantifies proficiency across individual technical benchmarks rather than simple pass/fail metrics.
- **Skill Classification**: Accurately classifies competency into **Novice**, **Intermediate**, or **Expert** tiers.
- **Detailed Explanations & Review**: Provides instant feedback, model answers, code breakdowns, and remediation notes for every question.

### 🗺️ Dynamic Persona-Aware Learning Paths
- **Tailored Curricula**: Generates ordered module pathways targeting diagnosed skill deficiencies.
- **Multi-Role Profiling**: Allows users to assess across multiple careers; independent learning graphs are preserved per role.
- **Role-Scoped Generation**: Gemini receives the selected role's competency definitions and must return modules covering only those competencies. Invalid or off-role responses are rejected in favor of an appropriate fallback curriculum.
- **Security Engineer Track**: Focuses on Application Security & OWASP, Identity & Access Management, Cloud Security & Infrastructure, and AI Security & LLM Threat Defense.
- **Legacy Path Repair**: Existing Security Engineer paths using generic competencies are regenerated when opened; completed skills are mapped to their security equivalents and kept completed.
- **Level-Aware Synthesized Lessons**:
  - **Novice Tier**: Mental models, fundamental syntax, interactive analogies, and step-by-step walkthroughs.
  - **Intermediate Tier**: Real-world architecture, error debugging, state orchestration, and performance tradeoffs.
  - **Expert Tier**: High-throughput distributed patterns, memory profiling, production resilience, and enterprise security.

### 💬 In-Module AI Chat Mentor
- Ask questions from a floating chat panel while reading a learning module.
- Mentor replies use the module lesson, recent conversation, and the learner's competency level as context.
- Chat history is scoped to the signed-in learner and module and is stored in MongoDB.
- Chat requests are handled by the backend; Gemini credentials are never sent to the browser.

### 🔄 Refreshable Lessons & Skill Growth Radar
- Regenerate a module explanation with a fresh real-world analogy and example; each refresh increments the module's `contentVersion`.
- Compare current competency scores on the dashboard with the first assessment baseline for the selected career track.

### 🏆 Interactive Skill Checkpoints
- Real-time diagnostic promotion challenges.
- Score 80%+ on targeted technical challenges to dynamically advance competencies and update radar charts.

### 💎 Next-Generation Visual Experience
- **AeroShards 3D Background**: GPU-accelerated interactive floating gem shards with physics-based repel dynamics.
- **Glassmorphic Theme**: Deep-space dark canvas (`#120F17`), neon violet/purple accents (`#A855F7`), and frosted glass panels.
- **Instant Client-Side Form Validation**: Real-time email RFC validation, password strength meters, error badges, and toggle visibility.
- **Smart 404 Route Protection**: Detects unrecognized URL paths and provides route recovery suggestions.

### 🍃 Resilient MongoDB Atlas Persistence
- Automated synchronization with cloud MongoDB Atlas clusters (`spring-boot-starter-data-mongodb`).
- Write-through persistence on all mutations (Users, Roles, Modules, Assessments, Results, Progress Records).
- Resilient local fallback to ensure continuous uptime during network partitions.

---

## 🏗️ Architecture Overview

```mermaid
graph TD
    User(["👤 Learner Browser"])

    subgraph Frontend ["⚛️  React 19 + Vite  (Port 5173)"]
        direction TB
        Landing["🏠 LandingPage"]
        Auth["🔐 Login / Register"]
        Roles["🎯 RoleSelection"]
        Quiz["📝 QuizView"]
        Result["📊 AssessmentResult"]
        Path["🗺️  LearningPath"]
        Module["📖 ModuleViewer"]
        Dash["📈 Dashboard"]
        Checkpoint["🏆 CheckpointModal"]
        AeroShards["💎 AeroShards WebGL Background"]
    end

    subgraph Backend ["☕ Spring Boot 3.2.5  (Port 8080)"]
        direction TB
        AuthCtrl["AuthController"]
        RoleCtrl["RoleController"]
        AssessCtrl["AssessmentController"]
        PathCtrl["LearningPathController"]
        ModCtrl["ModuleController"]
        DashCtrl["DashboardController"]
        CheckCtrl["CheckpointController"]

        AI_GW["🤖 AIGatewayService\ngemini-3.1-flash-lite"]
        AssessSvc["AssessmentService"]
        CurriculumSvc["CurriculumService"]
        ContentSvc["ContentSynthesisService"]
        ChatSvc["ModuleChatService"]
        EvalSvc["EvaluationService"]
        DataStore["🗄️  DataStore Coordinator\n(Write-through Cache)"]
    end

    subgraph Cloud ["☁️  External Cloud Services"]
        Gemini["🔮 Google Gemini API\ngemini-3.1-flash-lite"]
        Atlas[("🍃 MongoDB Atlas\nadaptiq database")]
    end

    User --> Landing
    Landing --> Auth
    Auth --> Roles
    Roles --> Quiz
    Quiz --> Result
    Result --> Path
    Path --> Module
    Module --> Checkpoint
    Dash -.-> DataStore

    Frontend -->|"REST /api"| Backend

    AuthCtrl --> DataStore
    RoleCtrl --> DataStore
    AssessCtrl --> AssessSvc
    PathCtrl --> CurriculumSvc
    ModCtrl --> ContentSvc
    ModCtrl --> ChatSvc
    DashCtrl --> DataStore
    CheckCtrl --> AssessSvc

    AssessSvc --> EvalSvc
    AssessSvc --> AI_GW
    CurriculumSvc --> AI_GW
    ContentSvc --> AI_GW
    ChatSvc --> AI_GW
    ChatSvc --> ChatRepo["ChatMessageRepository"]

    AI_GW -->|"Prompt Engineering"| Gemini
    DataStore -->|"Spring Data MongoDB"| Atlas
```

---

## 🛠️ Technology Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React 19, Vite 8, Lucide React, Vanilla CSS, AeroShards (WebGL) |
| **Backend** | Java 17, Spring Boot 3.2.5, Spring MVC, Spring Web |
| **Database** | MongoDB Atlas (Cloud), Spring Data MongoDB |
| **AI Engine** | Google Gemini API — `gemini-3.1-flash-lite` |
| **Build & Tooling** | Maven Wrapper (`mvnw`), Node.js / npm, Vite Proxy |

---

## 📂 Project Structure

```text
AdaptIQ/
├── backend/
│   ├── pom.xml                                   # Spring Boot dependencies & Maven build
│   ├── src/main/java/com/adaptivelearning/
│   │   ├── AdaptiveLearningApplication.java      # Application bootstrap entry point
│   │   ├── config/
│   │   │   └── WebConfig.java                    # Global CORS & reverse proxy filter
│   │   ├── controller/                           # REST API Controllers
│   │   │   ├── AuthController.java               # Register, login, session verify
│   │   │   ├── RoleController.java               # Roles & competencies catalog
│   │   │   ├── AssessmentController.java         # AI Quiz generation & submission
│   │   │   ├── LearningPathController.java       # Adaptive roadmap synthesis
│   │   │   ├── ModuleController.java             # Module reader & completion
│   │   │   ├── DashboardController.java          # Analytics, radar, streak logs
│   │   │   ├── SystemController.java             # Health & AI metadata
│   │   │   └── GlobalExceptionHandler.java       # 404 & route error handling
│   │   ├── model/                                # MongoDB Document Entities (@Document, @Id)
│   │   │   ├── User.java                         # User entity & credentials
│   │   │   ├── Role.java                         # Engineering career tracks
│   │   │   ├── Competency.java                   # Skills & benchmarks
│   │   │   ├── LearningPath.java                 # Personalized roadmaps
│   │   │   ├── LearningModule.java               # Modular lessons
│   │   │   ├── Quiz.java                         # Assessment questions & options
│   │   │   ├── QuizResult.java                   # User scores & answer history
│   │   │   └── ProgressRecord.java               # Historical progress timeline
│   │   ├── repository/                           # Spring Data MongoDB Repositories
│   │   │   ├── UserRepository.java
│   │   │   ├── RoleRepository.java
│   │   │   ├── CompetencyRepository.java
│   │   │   ├── LearningPathRepository.java
│   │   │   ├── ModuleRepository.java
│   │   │   ├── QuizRepository.java
│   │   │   ├── QuizResultRepository.java
│   │   │   ├── ProgressRecordRepository.java
│   │   │   └── DataStore.java                    # Persistence & caching coordinator
│   │   └── service/                              # Core Domain Services
│   │       ├── GeminiService.java                # Google Gemini API integration
│   │       ├── AssessmentService.java            # Diagnostic scoring & checkpoints
│   │       ├── LearningPathService.java          # Adaptive path generation
│   │       └── ContentSynthesisService.java      # Level-aware content synthesis
│   └── src/main/resources/
│       └── application.properties                # MongoDB Atlas URI & AI configs
│
├── frontend/
│   ├── index.html                                # Web app entry & fonts
│   ├── vite.config.js                            # Vite proxy configuration
│   ├── package.json                              # UI dependencies & scripts
│   └── src/
│       ├── App.jsx                               # Master app router & state coordinator
│       ├── main.jsx                              # React DOM mount point
│       ├── index.css                             # Global design system & tokens
│       ├── api.js                                # Frontend API client
│       ├── components/
│       │   ├── AeroShards.jsx                    # 3D interactive gem shader background
│       │   ├── AeroShards.css                    # WebGL canvas styling
│       │   ├── Navbar.jsx                        # Glassmorphic top navigation bar
│       │   ├── CheckpointModal.jsx               # Skill promotion challenge modal
│       │   └── NotFound.jsx                      # 404 error page with smart suggestions
│       └── pages/
│           ├── Login.jsx                         # Auth portal with live validations
│           ├── RoleSelection.jsx                 # Career path explorer & selection
│           ├── QuizView.jsx                      # Diagnostic test interface
│           ├── AssessmentResult.jsx              # Score breakdowns & radar chart
│           ├── LearningPath.jsx                  # Visual roadmap & module milestones
│           ├── ModuleViewer.jsx                  # Interactive lesson reader & quizzes
│           └── Dashboard.jsx                     # Progress analytics, streak & stats
└── README.md
```

---

## 🗄️ MongoDB Database Schema

The application persists data into the **`adaptiq`** database across 10 collections:

| Collection | Description | Primary Key | Key Attributes |
|---|---|---|---|
| `users` | User credentials & profiles | `id` (String) | `email`, `password`, `displayName`, `roleId`, `overallLevel` |
| `roles` | Engineering tracks | `id` (String) | `name`, `category`, `description`, `competencies` |
| `competencies` | Technical benchmarks | `id` (String) | `name`, `category`, `description`, `benchmarks` |
| `learning_paths` | Generated curricula | `id` (String) | `userId`, `roleId`, `moduleIds`, `completedModuleIds` |
| `modules` | Lesson content | `id` (String) | `title`, `competency`, `level`, `content`, `contentVersion` |
| `module_chat_messages` | Per-user, per-module mentor conversations | `id` (String) | `userId`, `moduleId`, `role`, `content`, `timestamp` |
| `auth_sessions` | Rotating refresh-token sessions | `id` (String) | `userId`, `refreshTokenHash`, `rememberMe`, `expiresAt` |
| `quizzes` | Diagnostic assessments | `id` (String) | `roleId`, `userId`, `questions`, `difficulty` |
| `quiz_results` | Submissions & metrics | `id` (String) | `userId`, `quizId`, `score`, `competencyScores` |
| `progress_records` | Activity milestones | `id` (String) | `userId`, `moduleId`, `timestamp`, `scoreEarned` |

---

## 🚀 Quickstart & Setup

### Prerequisites
- **Node.js**: v20.19+ or v22.12+
- **Java Development Kit (JDK)**: 17 or higher
- **Maven**: 3.8+ (or use the included `./mvnw` wrapper)
- **MongoDB Atlas Account**: Cloud cluster or local MongoDB instance

---

### 1. Clone the Repository
```bash
git clone https://github.com/kirankumarmaddukuri/AdaptIQ.git
cd AdaptIQ
```

---

### 2. Configure Backend
Open `backend/src/main/resources/application.properties` and verify your MongoDB Atlas and Gemini AI configurations:

```properties
# MongoDB Atlas Configuration
spring.data.mongodb.uri=${MONGODB_URI:mongodb+srv://<username>:<password>@<cluster-host>/adaptiq?retryWrites=true&w=majority&appName=Cluster0}
spring.data.mongodb.auto-index-creation=true

# Server Port
server.port=8080

# Google Gemini AI Configuration
gemini.api.key=${GEMINI_API_KEY:your_gemini_api_key_here}
gemini.model=${GEMINI_MODEL:gemini-3.1-flash-lite}

# Auth Token Secret
auth.token.secret=${AUTH_TOKEN_SECRET:your_long_random_secret_here}
auth.cookie.secure=${AUTH_COOKIE_SECURE:false}
```

> **Note**: Supply `MONGODB_URI`, `GEMINI_API_KEY`, and `AUTH_TOKEN_SECRET` via `backend/.env` (see `backend/.env.example`) or environment variables without modifying source files. Set `AUTH_COOKIE_SECURE=true` when serving over HTTPS.

---

### 3. Start the Backend Server
Open a terminal in the `backend/` directory:

```powershell
# Windows
.\mvnw spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```
The Spring Boot backend will start on: **`http://localhost:8080`**

---

### 4. Start the Frontend Application
Open a second terminal in the `frontend/` directory:

```bash
cd frontend
npm install
npm run dev
```
The Vite development server will start on: **`http://localhost:5173`**

---

## 📡 REST API Reference

| HTTP Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Register a new user profile with selected target career track |
| `POST` | `/api/auth/login` | Authenticate existing user with email and password |
| `POST` | `/api/auth/verify` | Verify current session / token |
| `POST` | `/api/auth/refresh` | Rotate the HttpOnly refresh cookie and return a fresh 15-minute access token |
| `POST` | `/api/auth/logout` | Revoke the current refresh session and clear its cookie |
| `GET` | `/api/roles` | Retrieve all 10 available engineering career roles |
| `GET` | `/api/roles/{roleId}` | Retrieve role details and associated competencies |
| `POST` | `/api/assessment/generate` | Generate dynamic role-targeted diagnostic questions |
| `POST` | `/api/assessment/submit` | Submit diagnostic answers and compute competency scores |
| `GET` | `/api/assessment/result/{quizId}` | Retrieve previous assessment breakdown and explanations |
| `POST` | `/api/learning-path/generate` | Synthesize an adaptive learning roadmap based on assessment results |
| `GET` | `/api/learning-path/{userId}` | Retrieve the active (or `?roleId=...`) learning path for the specified user |
| `GET` | `/api/learning-path/{userId}/all` | Retrieve all saved role learning paths for the specified user |
| `POST` | `/api/users/{userId}/switch-role` | Switch active career track and restore its saved competencies & curriculum |
| `GET` | `/api/modules/{moduleId}` | Fetch synthesized lesson content and exercises for a module |
| `POST` | `/api/modules/{moduleId}/regenerate` | Generate a fresh lesson explanation and increment its content version |
| `GET` | `/api/modules/{moduleId}/chat` | Retrieve the signed-in learner's chat history for a module |
| `POST` | `/api/modules/{moduleId}/chat` | Ask the AI mentor about the module; stores the learner message and mentor reply |
| `POST` | `/api/modules/{moduleId}/complete` | Mark a module as completed and update progress |
| `POST` | `/api/checkpoint/generate` | Generate a targeted skill promotion challenge |
| `POST` | `/api/checkpoint/submit` | Submit checkpoint results to promote competency level |
| `GET` | `/api/dashboard/{userId}` | Retrieve full dashboard data (radar metrics, streaks, history) |
| `GET` | `/api/system/info` | Fetch backend health, version, and active AI model name |

Access tokens expire after 15 minutes. The frontend refreshes once after a protected request returns `401` and retries the request. Refresh tokens are opaque, rotated on use, stored as hashes in `auth_sessions`, and sent in an HttpOnly cookie. **Remember me** sets a 30-day session; without it, the session expires after 24 hours. Both durations are maximum session lifetimes.

### Module chat request

Both chat endpoints require the normal bearer token and verify that the authenticated learner owns the module. Send a message of 1–2,000 characters:

```http
POST /api/modules/{moduleId}/chat
Authorization: Bearer <authToken>
Content-Type: application/json
```

```json
{ "message": "Can you explain this concept with an example?" }
```

The response contains the conversation, including the saved user and assistant messages:

```json
{
  "messages": [
    {
      "role": "user",
      "content": "Can you explain this concept with an example?",
      "timestamp": "2026-11-29T12:00:00"
    },
    {
      "role": "assistant",
      "content": "...",
      "timestamp": "2026-11-29T12:00:05"
    }
  ]
}
```

`GET /api/modules/{moduleId}/chat` returns the message array directly. Chat history is persisted in the `module_chat_messages` MongoDB collection.

The dashboard response includes `baselineCompetencyScores` for the first assessment on the selected role track, alongside `competencyRadarScores` for the current profile.

---

## 🧪 Verification & Testing

### Backend Unit & Integration Tests
```powershell
cd backend
.\mvnw test
```

### Frontend Production Build Check
```bash
cd frontend
npm run build
```

---

## 🙏 Acknowledgments

- **UI Aesthetics**: Inspired by [ReactBits AeroShards](https://reactbits.dev/backgrounds/aero-shards)
- **AI Infrastructure**: Powered by [Google Gemini](https://ai.google.dev/)
- **Database**: Cloud persistence managed by [MongoDB Atlas](https://www.mongodb.com/atlas)

