import React from "react";
import UserContext from "../context/UserContext";


export default function UserProfile() {
    const user = React.useContext(UserContext);

    return (
        <div>
            <h2>User Profile</h2>
            <p>Name: {user.name}</p>
            <p>Age: {user.age}</p>
        </div>
    )
}