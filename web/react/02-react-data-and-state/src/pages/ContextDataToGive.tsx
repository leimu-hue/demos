import UserProfile from "../components/UserProfile";

import UserContext from "../context/UserContext";

export default function ContextDataToGive() {

    return (
        <UserContext.Provider value={{ name: "John Doe", age: 30 }}>
            <UserProfile />
        </UserContext.Provider>
    );

}