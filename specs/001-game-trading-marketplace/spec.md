# Feature Specification: Game Trading Marketplace

**Feature Branch**: `001-game-trading-marketplace`

**Created**: 2026-06-25

**Status**: Draft

**Input**: User description: "交易游戏的集市平台，玩家可以发布自己想要售卖的信息（宠物装备，丹药，账号等），发布自己的求购信息，删除自己发布的信息，浏览别人发布的信息。PC网页端和手机网页端。"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Browse Game Listings (Priority: P1)

Visitors can browse all public listings without logging in. The platform displays selling and wanted listings with category filtering, keyword search, and pagination.

**Why this priority**: Browsing is the primary entry point for all users. It must work without authentication to maximize reach and demonstrate platform value immediately. This is the MVP core.

**Independent Test**: Can be fully tested by visiting the homepage and verifying that listings load, filters work, search returns relevant results, and pagination functions correctly. No login required.

**Acceptance Scenarios**:

1. **Given** the platform has public listings, **When** a visitor opens the homepage, **Then** the system displays a paginated list of active listings with title, price, category, and posting time
2. **Given** a visitor is on the listing page, **When** they select the "Pet Equipment" category, **Then** only listings in that category are displayed
3. **Given** a visitor is on the listing page, **When** they type "Dragon Slayer" in the search box and submit, **Then** listings matching the keyword in title or description are shown
4. **Given** there are 50 listings in the system, **When** a visitor navigates to page 3 with 20 items per page, **Then** listings 41-50 are displayed and pagination controls reflect the correct page

---

### User Story 2 - User Registration and Login (Priority: P1)

Players can register an account with a username, password, and contact information. They can log in and log out. Authentication is required only for posting, editing, and deleting listings.

**Why this priority**: Authentication is the foundation for all user-specific operations (posting, managing listings). Without it, users cannot create content, which is essential for the marketplace to function.

**Independent Test**: Can be fully tested by completing the registration flow, logging in, verifying the session persists across page navigation, and logging out. No dependency on listing features.

**Acceptance Scenarios**:

1. **Given** a visitor has not registered, **When** they fill in username, password, and contact info and submit registration, **Then** a new user account is created and they are automatically logged in
2. **Given** a registered user is not logged in, **When** they enter correct username and password and submit, **Then** the system validates credentials and redirects to the homepage with their profile displayed
3. **Given** a user is logged in, **When** they click the logout button, **Then** the session is cleared and the user must log in again to access protected features
4. **Given** a user enters an incorrect password, **When** they attempt to log in, **Then** the system shows "Invalid username or password" and denies access
5. **Given** a visitor is not logged in, **When** they attempt to access the "Post Listing" page, **Then** they are redirected to the login page

---

### User Story 3 - Post Selling Listing (Priority: P1)

Logged-in users can create selling listings by selecting a category, filling in title, description, price, uploading images, and providing contact information.

**Why this priority**: Posting selling listings is the core value proposition of the marketplace. Without sellers creating listings, the platform has no content for buyers to browse.

**Independent Test**: Can be fully tested by logging in, navigating to the post page, filling out all required fields, submitting the form, and verifying the new listing appears in the public list.

**Acceptance Scenarios**:

1. **Given** a user is logged in, **When** they click "Post for Sale", **Then** a form is displayed with fields for category, title, description, price, image upload, and contact info
2. **Given** a user fills out the selling form completely, **When** they click submit, **Then** the system saves the listing, shows "Posted successfully", and the listing appears in the public list
3. **Given** a user leaves the title or price field empty, **When** they attempt to submit, **Then** the system shows validation errors and prevents submission
4. **Given** a user selects the "Game Account" category, **When** filling the form, **Then** additional fields for server, level, and character name are shown
5. **Given** a user uploads images, **When** the form is submitted, **Then** images are stored locally and associated with the listing

---

### User Story 4 - Post Wanted/Buying Listing (Priority: P2)

Logged-in users can create wanted listings describing items they wish to buy, with budget price and contact information.

**Why this priority**: Wanted listings add bidirectional liquidity to the marketplace. They are valuable but not as critical as selling listings for the initial MVP.

**Independent Test**: Can be fully tested by logging in, navigating to the "Post Wanted" page, filling out the form, and verifying the wanted listing appears in the wanted section.

**Acceptance Scenarios**:

1. **Given** a user is logged in, **When** they click "Post Wanted", **Then** a form is displayed with fields for category, item description, budget price range, and contact info
2. **Given** a user fills out the wanted form completely, **When** they click submit, **Then** the system saves the wanted listing and shows "Posted successfully"
3. **Given** a wanted listing includes a budget range of 500-1000, **When** other users browse the wanted section, **Then** the budget is displayed as "Budget: 500-1000"

---

### User Story 5 - Manage and Delete Own Listings (Priority: P2)

Logged-in users can view all listings they have posted and delete any of them. Users cannot delete listings posted by others.

**Why this priority**: Content management is essential for user trust and platform hygiene. Users must control their own posts. However, it does not block the core marketplace flow.

**Independent Test**: Can be fully tested by logging in, navigating to "My Listings", verifying all personal listings are shown, deleting one, and confirming it no longer appears publicly.

**Acceptance Scenarios**:

1. **Given** a user is logged in and has posted listings, **When** they navigate to "My Listings", **Then** all their selling and wanted listings are displayed sorted by posting time
2. **Given** a user is viewing "My Listings", **When** they click the delete button on one of their listings, **Then** a confirmation dialog appears, and upon confirmation the listing is removed from public view
3. **Given** User A is logged in, **When** they attempt to delete a listing posted by User B (e.g., via direct API call), **Then** the system rejects the operation with "Permission denied"
4. **Given** a listing has been deleted, **When** a visitor accesses the listing via a direct URL, **Then** the system shows "This listing has been removed or does not exist"

---

### User Story 6 - Admin Dashboard (Priority: P2)

Administrators can log in to a dedicated backend to review all listings, hide or delete inappropriate content, manage categories, and view platform statistics.

**Why this priority**: An admin dashboard is necessary for content governance and platform maintenance. Given the user explicitly requested a backend management system, it is included as P2.

**Independent Test**: Can be fully tested by logging in as an admin, verifying the dashboard loads, checking that all listings are visible, hiding a listing, and confirming it disappears from the public view.

**Acceptance Scenarios**:

1. **Given** an admin is logged into the backend, **When** they open the listings management page, **Then** all listings (active and hidden) are displayed with filtering and search
2. **Given** an admin views a listing, **When** they click "Hide", **Then** the listing is no longer visible to the public but remains in the database
3. **Given** an admin is in the category management section, **When** they add a new category "Rare Mounts", **Then** the new category appears in the public category filter
4. **Given** an admin views the dashboard, **Then** platform statistics are displayed: total listings, total users, listings by category, listings in the last 7 days

---

### User Story 7 - Responsive Multi-Device Support (Priority: P2)

The platform provides a consistent and usable experience on both PC browsers (>= 1024px) and mobile browsers (< 768px).

**Why this priority**: The user explicitly requires both PC and mobile web support. Responsive design is a delivery requirement, not a core business feature.

**Independent Test**: Can be fully tested by opening the platform in a browser, using developer tools to switch between desktop and mobile viewports, and verifying layout adapts correctly.

**Acceptance Scenarios**:

1. **Given** a visitor uses a PC browser (width > 1024px), **When** they view the listing page, **Then** listings are displayed in a multi-column grid with a horizontal navigation bar
2. **Given** a visitor uses a mobile browser (width < 768px), **When** they view the listing page, **Then** listings are displayed in a single-column layout with a hamburger menu
3. **Given** a user is on mobile viewing a listing detail, **When** they tap the "Contact Seller" button, **Then** the contact information is displayed with one-tap copy functionality
4. **Given** a visitor uses a tablet (width 768-1024px), **When** they browse the platform, **Then** a two-column grid is used with appropriately sized touch targets

---

### User Story 8 - Listing Details and Contact (Priority: P3)

Users can click on a listing to view full details and see the poster's contact information.

**Why this priority**: Detail pages enhance user experience but are not strictly required for the core marketplace flow. Contact information could theoretically be shown in the list view.

**Independent Test**: Can be fully tested by clicking any listing card from the list and verifying all fields display correctly and contact info is accessible.

**Acceptance Scenarios**:

1. **Given** a visitor is on the listing page, **When** they click any listing card, **Then** they are taken to a detail page showing the full description, images, poster name, posting time, and contact info
2. **Given** a visitor is on a listing detail page, **When** they click "Contact Seller", **Then** the seller's contact method (QQ / WeChat / phone) is displayed with a copy button
3. **Given** a listing has multiple images, **When** a visitor clicks an image on the detail page, **Then** an image viewer opens supporting swipe/click navigation between images

---

## Edge Cases

- What happens when a user inputs a description longer than the maximum allowed length (e.g., 10,000 characters)? Should the system truncate or reject?
- How does the system handle a listing with uploaded images where one or more image files are corrupted or in an unsupported format?
- What happens when 10,000+ users simultaneously browse the same popular listing? What caching strategy should be applied?
- How does the system handle a user posting a listing with a price of 0 or a negative number?
- How should the system respond when a user attempts to delete a listing that has already been deleted (e.g., double-clicking the delete button or refreshing the page after deletion)?
- What happens when a visitor tries to access the admin dashboard without admin privileges?
- How does the system handle duplicate postings where the same user submits nearly identical content within 5 minutes?
- What happens when a user enters invalid contact information (e.g., "123" as a phone number)? Should format validation be enforced?

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST provide user registration, collecting username, password, and contact info; passwords MUST be encrypted
- **FR-002**: System MUST provide user login/logout with session-based authentication; sessions MUST expire after 7 days of inactivity
- **FR-003**: Authentication MUST only be required for posting, editing, and deleting listings; browsing and searching MUST be publicly accessible without login
- **FR-004**: Logged-in users MUST be able to post selling listings containing: category, title, description, price, local image files, and contact info
- **FR-005**: Logged-in users MUST be able to post wanted listings containing: category, item description, budget price, and contact info
- **FR-006**: Logged-in users MUST be able to view all listings they have posted in a "My Listings" page
- **FR-007**: Logged-in users MUST be able to delete their own listings; deletion MUST be a soft delete (status changed, not physically removed)
- **FR-008**: The system MUST prevent users from deleting or modifying listings posted by other users
- **FR-009**: All visitors MUST be able to browse public selling and wanted listings without authentication
- **FR-010**: The listing list MUST support pagination with a configurable number of items per page (default 20)
- **FR-011**: The listing list MUST support filtering by category (at minimum: Pet Equipment, Elixirs, Game Account, Other)
- **FR-012**: The listing list MUST support keyword search across title and description fields
- **FR-013**: The system MUST provide a listing detail page showing all listing information and poster contact details
- **FR-014**: Images uploaded by users MUST be stored on the local filesystem; the system MUST validate file type (JPEG, PNG, WEBP) and size (max 5MB per image, max 5 images per listing)
- **FR-015**: The frontend MUST implement responsive design adapting to PC (>= 1024px), tablet (768-1024px), and mobile (< 768px) viewports
- **FR-016**: All forms MUST have client-side validation for required fields, format, and length
- **FR-017**: The server MUST validate and sanitize all user inputs to prevent SQL injection and XSS attacks
- **FR-018**: The system MUST provide an admin backend accessible only to users with admin role
- **FR-019**: Admins MUST be able to view all listings, hide listings from public view, delete listings, and manage categories
- **FR-020**: Admins MUST be able to view platform statistics including total listings, total users, and activity metrics

### Key Entities *(include if feature involves data)*

- **User**: Represents a registered player. Attributes: ID, username, encrypted password, contact info, role (user/admin), registration time, last login time. Relationship: one-to-many with Listing.
- **Listing**: Represents a posted item (selling or wanted). Attributes: ID, type (sell/wanted), category, title, description, price, image paths (local filesystem), contact info, poster ID (User), posting time, update time, status (active/hidden/deleted). Core business entity.
- **Category**: Represents a product category. Attributes: ID, name, sort order, icon. Used to organize and filter listings.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users see the complete listing list within 2.5 seconds on standard network conditions (Largest Contentful Paint)
- **SC-002**: 90% of users can complete a listing post (from clicking "Post" to success message) within 3 minutes
- **SC-003**: API endpoints serving listing data respond within 200ms at p95 under 100 concurrent users
- **SC-004**: Paginated list data renders within 500ms from request to fully rendered page
- **SC-005**: Core user operations (browse, search, post, delete) succeed at 99% or higher rate on both PC and mobile without JavaScript errors or page crashes
- **SC-006**: Image upload completes within 5 seconds for a 5MB image on a 4G network

## Assumptions

- Users access the platform with modern browsers (Chrome >= 80, Safari >= 13, Firefox >= 75); Internet Explorer is not supported
- The platform acts solely as an information intermediary and does not handle online payments, escrow, or transaction settlement
- Users communicate and complete transactions through external channels (WeChat, QQ, phone) based on contact info exchanged on the platform
- Initial data volume is expected to be under 10,000 listings; database design does not require sharding but should allow future scaling
- The admin backend is accessed via a separate URL path (e.g., /admin) and uses the same authentication system with role-based access control
- Image files are stored on the server's local filesystem; backup and disk space management are infrastructure concerns outside the application scope
