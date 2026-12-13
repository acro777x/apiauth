-- Lab schema (from upstream db.sql, MySQL dialect -> H2 MySQL mode; seed rows omitted)
create table users (
    userId int primary key auto_increment,
    username varchar(20) unique,
    password varchar(20)
);
create table friend (
    userId int,
    friendId int
);
create table message_session (
    sessionId int primary key auto_increment,
    lastTime datetime
);
create table message_session_user (
    sessionId int,
    userId int
);
create table message (
    messageId int primary key auto_increment,
    fromId int,
    sessionId int,
    content varchar(2048),
    postTime datetime
);
