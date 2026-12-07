CREATE DATABASE IF NOT EXISTS LASO;
USE LASO;

CREATE TABLE IF NOT EXISTS members (
    studentid INT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    email VARCHAR(50) NOT NULL UNIQUE,
    phoneNumber VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS events (
    eventid INT PRIMARY KEY AUTO_INCREMENT,
    eventName VARCHAR(50) NOT NULL,
    eventDate DATE NOT NULL,
    eventLocation VARCHAR(100) NOT NULL,
    budget DECIMAL(10,2) NOT NULL,
    description TEXT,
    supplies TEXT
);

CREATE TABLE IF NOT EXISTS attendance (
    attendanceid INT PRIMARY KEY AUTO_INCREMENT,
    studentid INT NOT NULL,
    eventid INT NOT NULL,
    UNIQUE (studentid, eventid),
    FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE,
    FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS officers (
    officerid INT PRIMARY KEY AUTO_INCREMENT,
    studentid INT NOT NULL UNIQUE,
    position VARCHAR(50) NOT NULL,
    FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS fundraisers (
    fundraiserid INT PRIMARY KEY AUTO_INCREMENT,
    eventid INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    description TEXT,
    supplies TEXT,
    goal DECIMAL(10,2) NOT NULL,
    raised DECIMAL(10,2) NOT NULL DEFAULT 0,
    date DATE NOT NULL,
    soldItems TEXT,
    FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS committees (
    committeeid INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    chair_studentid INT,
    FOREIGN KEY (chair_studentid) REFERENCES members(studentid) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS noche_latina_budgets (
    budgetid INT PRIMARY KEY AUTO_INCREMENT,
    event_year INT NOT NULL,
    category VARCHAR(100) NOT NULL,
    planned_amount DECIMAL(10,2) NOT NULL,
    notes TEXT,
    UNIQUE (event_year, category)
);

CREATE TABLE IF NOT EXISTS committee_members (
    committee_member_id INT PRIMARY KEY AUTO_INCREMENT,
    committeeid INT NOT NULL,
    studentid INT NOT NULL,
    role VARCHAR(50) NOT NULL DEFAULT 'Member',
    joined_date DATE NOT NULL,
    UNIQUE (committeeid, studentid),
    FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE CASCADE,
    FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS tasks (
    taskid INT PRIMARY KEY AUTO_INCREMENT,
    committeeid INT NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT,
    assigned_studentid INT,
    due_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'Not started',
    FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE CASCADE,
    FOREIGN KEY (assigned_studentid) REFERENCES members(studentid) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS expenses (
    expenseid INT PRIMARY KEY AUTO_INCREMENT,
    studentid INT,
    eventid INT,
    committeeid INT,
    budgetid INT,
    description VARCHAR(255) NOT NULL,
    vendor VARCHAR(100),
    amount DECIMAL(10,2) NOT NULL,
    expense_date DATE NOT NULL,
    FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE SET NULL,
    FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE SET NULL,
    FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE SET NULL,
    FOREIGN KEY (budgetid) REFERENCES noche_latina_budgets(budgetid) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS purchases (
    purchaseid INT PRIMARY KEY AUTO_INCREMENT,
    fundraiserid INT,
    budgetid INT,
    item VARCHAR(100) NOT NULL,
    quantity INT NOT NULL,
    unit_cost DECIMAL(10,2) NOT NULL,
    sold_quantity INT NOT NULL DEFAULT 0,
    purchase_date DATE NOT NULL,
    vendor VARCHAR(100),
    notes TEXT,
    CHECK (quantity >= 0),
    CHECK (sold_quantity >= 0 AND sold_quantity <= quantity),
    FOREIGN KEY (fundraiserid) REFERENCES fundraisers(fundraiserid) ON DELETE SET NULL,
    FOREIGN KEY (budgetid) REFERENCES noche_latina_budgets(budgetid) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS reimbursements (
    reimbursementid INT PRIMARY KEY AUTO_INCREMENT,
    expenseid INT NOT NULL UNIQUE,
    requested_by INT NOT NULL,
    request_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'Pending',
    approved_by INT,
    paid_date DATE,
    notes TEXT,
    FOREIGN KEY (expenseid) REFERENCES expenses(expenseid) ON DELETE CASCADE,
    FOREIGN KEY (requested_by) REFERENCES members(studentid) ON DELETE CASCADE,
    FOREIGN KEY (approved_by) REFERENCES members(studentid) ON DELETE SET NULL
);
