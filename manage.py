"""Meow Hub 命令行管理工具，在服务器上与 main.py 同目录运行：

    venv/bin/python manage.py create-user <用户名>   # 交互输入密码，关闭注册时用来建号
    venv/bin/python manage.py reset-password <用户名>
"""
import sys
import getpass

from fastapi import HTTPException

import main


def read_password() -> str:
    pw = getpass.getpass("密码（8-128 位）：")
    if pw != getpass.getpass("再次输入："):
        raise SystemExit("两次输入的密码不一致")
    return pw


def create_user(username: str):
    db = main.SessionLocal()
    try:
        user = main.create_user(db, username, read_password())
        print(f"已创建用户 {user.username}")
        print(f"推送 token：{user.token}")
    finally:
        db.close()


def reset_password(username: str):
    db = main.SessionLocal()
    try:
        user = db.query(main.User).filter(main.User.username == main.normalize_username(username)).first()
        if not user:
            raise SystemExit(f"用户 {username} 不存在")
        password = read_password()
        main.validate_new_password(password)
        user.password = main.hash_password(password)
        db.commit()
        print(f"已重置 {user.username} 的密码")
    finally:
        db.close()


COMMANDS = {"create-user": create_user, "reset-password": reset_password}

if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in COMMANDS:
        raise SystemExit(__doc__)
    try:
        COMMANDS[sys.argv[1]](sys.argv[2])
    except HTTPException as e:
        raise SystemExit(e.detail)
